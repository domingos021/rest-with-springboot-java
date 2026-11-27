package com.dinisjovete.restwithspringbootjava.services.upload_download;

import com.dinisjovete.restwithspringbootjava.config.upload.FileStorageConfig;
import com.dinisjovete.restwithspringbootjava.exception.upload.FileStorageException;
import com.dinisjovete.restwithspringbootjava.exception.upload.InvalidFileException;
import com.dinisjovete.restwithspringbootjava.exception.upload.StoredFileNotFoundException;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Serviço responsável por salvar, carregar e excluir arquivos no disco.
 *
 * <p>Regras de segurança aplicadas:</p>
 * <ul>
 *   <li>Só são aceitas extensões presentes no conjunto permitido para cada operação.</li>
 *   <li>O conteúdo real do arquivo é conferido pelos primeiros bytes (assinatura, ou
 *       <i>magic bytes</i>), para impedir, por exemplo, um executável renomeado para
 *       {@code .pdf}.</li>
 *   <li>O nome original enviado pelo cliente nunca é usado como nome no disco; é gerado
 *       um nome único (UUID), o que evita sobrescrever arquivos e reduz o risco de
 *       <i>path traversal</i> pelo nome.</li>
 *   <li>Como proteção adicional, confirma-se que o destino fica diretamente dentro do
 *       diretório de upload.</li>
 * </ul>
 *
 * <p>O upload de vários arquivos ({@link #storeFiles(MultipartFile[])}) funciona no modelo
 * <i>tudo ou nada</i>: todos são validados antes de qualquer gravação e, se a gravação
 * falhar no meio, os arquivos já salvos naquela chamada são apagados.</p>
 */
@Service
public class FileStorageService {

    /**
     * Extensões permitidas para o upload genérico, em minúsculas e sem ponto.
     */
    private static final Set<String> ALLOWED_EXTENSIONS =
            Set.of("jpg", "jpeg", "png", "gif", "pdf", "txt", "csv");

    /**
     * Extensões de imagem permitidas nos fluxos específicos de imagem.
     */
    public static final Set<String> IMAGE_EXTENSIONS =
            Set.of("jpg", "jpeg", "png");

    /**
     * Extensões de arquivos de texto puro, que não têm assinatura fixa nos primeiros bytes.
     */
    private static final Set<String> TEXT_EXTENSIONS = Set.of("txt", "csv");

    /**
     * Assinaturas (primeiros bytes) esperadas para cada extensão binária.
     * Um arquivo só é aceito se começar com uma das assinaturas da sua extensão.
     */
    private static final Map<String, List<byte[]>> SIGNATURES = Map.of(
            "jpg", List.of(bytes(0xFF, 0xD8, 0xFF)),
            "jpeg", List.of(bytes(0xFF, 0xD8, 0xFF)),
            "png", List.of(bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)),
            "gif", List.of(ascii("GIF87a"), ascii("GIF89a")),
            "pdf", List.of(ascii("%PDF-"))
    );

    /**
     * Quantidade de bytes lidos do início do arquivo para a verificação de conteúdo.
     */
    private static final int HEADER_SIZE = 512;

    /**
     * Diretório absoluto e normalizado onde os arquivos são salvos.
     * O valor vem de {@code file.upload-dir}.
     */
    private final Path uploadDir;

    // ---------------------------------------------------------------------
    // Construtor
    // ---------------------------------------------------------------------

    /**
     * Prepara o diretório de upload.
     *
     * <p>O Spring injeta o {@link FileStorageConfig}, que contém o valor da propriedade
     * {@code file.upload-dir}. O caminho é convertido para absoluto e normalizado, e o
     * diretório é criado caso ainda não exista. Se a criação falhar, a aplicação não inicia
     * (<i>fail-fast</i>).</p>
     *
     * @param fileStorageConfig configuração com o caminho do diretório de upload
     * @throws FileStorageException se não for possível criar o diretório
     */
    public FileStorageService(FileStorageConfig fileStorageConfig) {
        this.uploadDir = Paths.get(fileStorageConfig.getUploadDir())
                .toAbsolutePath()
                .normalize();

        try {
            Files.createDirectories(this.uploadDir);
        } catch (IOException exception) {
            throw new FileStorageException(
                    "Não foi possível criar o diretório onde os arquivos seriam salvos.",
                    exception);
        }
    }

    // ---------------------------------------------------------------------
    // API pública
    // ---------------------------------------------------------------------

    /**
     * Valida e salva um arquivo usando as extensões permitidas para o upload genérico.
     *
     * <p>Este método preserva o comportamento utilizado pelo {@code FileController} para
     * o upload genérico. O tamanho máximo continua sujeito ao limite multipart global
     * configurado no Spring.</p>
     *
     * @param file arquivo enviado pelo cliente
     * @return nome com que o arquivo foi salvo no disco (UUID + extensão)
     * @throws InvalidFileException se o arquivo não passar nas validações
     * @throws FileStorageException se não for possível ler ou gravar o arquivo
     */
    public String storeFile(MultipartFile file) {
        return storeFile(file, ALLOWED_EXTENSIONS);
    }

    /**
     * Valida e salva um arquivo usando extensões específicas, sem impor um limite
     * adicional de tamanho nesta camada.
     *
     * <p>Use esta sobrecarga quando o fluxo depender apenas da restrição global multipart
     * do Spring. Para aplicar um limite próprio ao caso de uso, utilize a sobrecarga que
     * também recebe {@code maxSizeBytes}.</p>
     *
     * @param file arquivo enviado pelo cliente
     * @param allowedExtensions extensões permitidas, em minúsculas e sem ponto
     * @return nome com que o arquivo foi salvo no disco (UUID + extensão)
     * @throws IllegalArgumentException se o conjunto for nulo, vazio ou contiver extensões
     *                                  que o serviço não suporta
     * @throws InvalidFileException se o arquivo não passar nas validações
     * @throws FileStorageException se não for possível ler ou gravar o arquivo
     */
    public String storeFile(MultipartFile file, Set<String> allowedExtensions) {
        validateAllowedExtensions(allowedExtensions);

        String extension = validate(file, allowedExtensions);
        return storeValidatedFile(file, extension);
    }

    /**
     * Valida e salva um arquivo usando extensões e limite de tamanho específicos.
     *
     * <p>O limite é informado em bytes. Essa abordagem permite que cada fluxo da aplicação
     * aplique a política adequada sem tornar o serviço dependente de uma entidade específica.</p>
     *
     * @param file arquivo enviado pelo cliente
     * @param allowedExtensions extensões permitidas, em minúsculas e sem ponto
     * @param maxSizeBytes tamanho máximo permitido, em bytes
     * @return nome com que o arquivo foi salvo no disco (UUID + extensão)
     * @throws IllegalArgumentException se as extensões forem inválidas ou o limite não for positivo
     * @throws InvalidFileException se o arquivo estiver vazio, exceder o limite ou não passar
     *                              nas validações de extensão e conteúdo
     * @throws FileStorageException se não for possível ler ou gravar o arquivo
     */
    public String storeFile(
            MultipartFile file,
            Set<String> allowedExtensions,
            long maxSizeBytes
    ) {
        validateAllowedExtensions(allowedExtensions);
        validateMaxSize(maxSizeBytes);

        String extension = validate(file, allowedExtensions, maxSizeBytes);
        return storeValidatedFile(file, extension);
    }

    /**
     * Valida e salva vários arquivos no disco, no modelo <i>tudo ou nada</i>.
     *
     * <p>Funciona em duas passadas:</p>
     * <ol>
     *   <li><b>Validação:</b> todos os arquivos são validados antes de qualquer gravação.
     *       Se algum for inválido, nada é escrito no disco.</li>
     *   <li><b>Gravação:</b> cada arquivo recebe um nome único (UUID) e é copiado para o
     *       destino. Se houver erro no meio, os arquivos já gravados nesta chamada são
     *       apagados.</li>
     * </ol>
     *
     * @param files arquivos recebidos do cliente (campo {@code files})
     * @return nomes salvos no disco, na mesma ordem dos arquivos recebidos
     * @throws InvalidFileException se nenhum arquivo for enviado ou se algum for inválido
     * @throws FileStorageException se não for possível ler ou gravar algum arquivo
     */
    public List<String> storeFiles(MultipartFile[] files) {
        if (files == null || files.length == 0) {
            throw new InvalidFileException("Nenhum arquivo foi enviado.");
        }

        // Valida todos antes de gravar qualquer arquivo.
        List<String> extensions = Arrays.stream(files)
                .map(this::validate)
                .toList();

        // Guardam os arquivos gravados nesta chamada para permitir a limpeza em caso de erro.
        List<Path> savedPaths = new ArrayList<>();
        List<String> storedFileNames = new ArrayList<>();

        try {
            for (int i = 0; i < files.length; i++) {
                String storedFileName = UUID.randomUUID() + "." + extensions.get(i);
                Path target = resolveTargetPath(storedFileName);

                copyToTarget(files[i], target);

                savedPaths.add(target);
                storedFileNames.add(storedFileName);
            }
        } catch (RuntimeException exception) {
            // Mantém a exceção original caso a limpeza também encontre um erro.
            savedPaths.forEach(this::deleteQuietly);
            throw exception;
        }

        return storedFileNames;
    }

    /**
     * Carrega um arquivo já salvo para download.
     *
     * <p>O nome recebido pode vir de uma URL e, portanto, não é confiável. Ele passa pela
     * validação de caminho para garantir que o arquivo esteja diretamente dentro do diretório
     * de upload.</p>
     *
     * @param fileName nome salvo no disco
     * @return o arquivo como {@link Resource}
     * @throws InvalidFileException se o nome ou o caminho forem inválidos
     * @throws StoredFileNotFoundException se o arquivo não existir ou não puder ser lido
     */
    public Resource loadFileAsResource(String fileName) {
        Path filePath = resolveTargetPath(fileName);

        try {
            Resource resource = new UrlResource(filePath.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            }
        } catch (MalformedURLException exception) {
            throw new StoredFileNotFoundException(
                    "Arquivo não encontrado: " + fileName,
                    exception);
        }

        throw new StoredFileNotFoundException("Arquivo não encontrado: " + fileName);
    }

    /**
     * Exclui um arquivo pelo nome armazenado.
     *
     * <p>O caminho é validado antes da exclusão para impedir que a operação alcance arquivos
     * fora do diretório de upload. Se o arquivo não existir, nenhuma alteração é feita.</p>
     *
     * @param fileName nome do arquivo salvo no disco
     * @throws InvalidFileException se o nome ou o caminho forem inválidos
     * @throws FileStorageException se ocorrer um erro durante a exclusão
     */
    public void deleteFile(String fileName) {
        Path filePath = resolveTargetPath(fileName);

        try {
            Files.deleteIfExists(filePath);
        } catch (IOException exception) {
            throw new FileStorageException(
                    "Não foi possível excluir o arquivo: " + fileName,
                    exception);
        }
    }

    // ---------------------------------------------------------------------
    // Métodos auxiliares: armazenamento e validação
    // ---------------------------------------------------------------------

    /**
     * Gera um nome único, resolve o caminho de destino e grava o arquivo validado.
     *
     * @param file arquivo a gravar
     * @param extension extensão previamente validada
     * @return nome gerado para o arquivo
     */
    private String storeValidatedFile(MultipartFile file, String extension) {
        String storedFileName = UUID.randomUUID() + "." + extension;
        Path target = resolveTargetPath(storedFileName);

        copyToTarget(file, target);
        return storedFileName;
    }

    /**
     * Aplica todas as validações de um arquivo para o upload genérico e devolve a extensão
     * aprovada.
     *
     * @param file arquivo a validar
     * @return extensão aprovada, em minúsculas e sem ponto
     */
    private String validate(MultipartFile file) {
        return validate(file, ALLOWED_EXTENSIONS);
    }

    /**
     * Aplica as validações de arquivo usando o conjunto de extensões informado.
     *
     * @param file arquivo a validar
     * @param allowedExtensions extensões aceitas
     * @return extensão aprovada, em minúsculas e sem ponto
     */
    private String validate(MultipartFile file, Set<String> allowedExtensions) {
        validateNotEmpty(file);

        String extension = extractAllowedExtension(file, allowedExtensions);
        validateContentMatchesExtension(file, extension);

        return extension;
    }

    /**
     * Aplica as validações de arquivo, incluindo o limite máximo de tamanho.
     *
     * @param file arquivo a validar
     * @param allowedExtensions extensões aceitas
     * @param maxSizeBytes tamanho máximo permitido, em bytes
     * @return extensão aprovada, em minúsculas e sem ponto
     * @throws InvalidFileException se o arquivo exceder o tamanho permitido ou falhar nas validações
     */
    private String validate(
            MultipartFile file,
            Set<String> allowedExtensions,
            long maxSizeBytes
    ) {
        validateNotEmpty(file);
        validateFileSize(file, maxSizeBytes);

        String extension = extractAllowedExtension(file, allowedExtensions);
        validateContentMatchesExtension(file, extension);

        return extension;
    }

    /**
     * Confirma que o conjunto informado contém somente extensões suportadas pelo serviço.
     *
     * @param allowedExtensions conjunto de extensões a validar
     * @throws IllegalArgumentException se o conjunto for nulo, vazio ou tiver extensão não suportada
     */
    private void validateAllowedExtensions(Set<String> allowedExtensions) {
        if (allowedExtensions == null
                || allowedExtensions.isEmpty()
                || !ALLOWED_EXTENSIONS.containsAll(allowedExtensions)) {
            throw new IllegalArgumentException(
                    "O conjunto de extensões deve ser não vazio e conter apenas formatos suportados.");
        }
    }

    /**
     * Confirma que o limite máximo informado é positivo.
     *
     * @param maxSizeBytes tamanho máximo em bytes
     * @throws IllegalArgumentException se o limite for menor ou igual a zero
     */
    private void validateMaxSize(long maxSizeBytes) {
        if (maxSizeBytes <= 0) {
            throw new IllegalArgumentException(
                    "O tamanho máximo deve ser maior que zero.");
        }
    }

    /**
     * Rejeita arquivos nulos ou sem conteúdo.
     *
     * @param file arquivo a verificar
     * @throws InvalidFileException se o arquivo for nulo ou vazio
     */
    private void validateNotEmpty(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileException(
                    "O arquivo " + describe(file) + " está vazio.");
        }
    }

    /**
     * Confirma que o tamanho do arquivo não excede o limite informado.
     *
     * @param file arquivo a verificar
     * @param maxSizeBytes tamanho máximo permitido, em bytes
     * @throws InvalidFileException se o arquivo exceder o limite
     */
    private void validateFileSize(MultipartFile file, long maxSizeBytes) {
        if (file.getSize() > maxSizeBytes) {
            throw new InvalidFileException(
                    "O arquivo " + describe(file)
                            + " excede o tamanho máximo permitido de "
                            + maxSizeBytes + " bytes.");
        }
    }

    /**
     * Obtém a extensão do nome original e confirma que ela está permitida.
     *
     * <p>O nome original é usado somente para descobrir a extensão. Ele nunca é usado para
     * compor o caminho do arquivo no disco.</p>
     *
     * @param file arquivo enviado
     * @param allowedExtensions extensões aceitas para esta operação
     * @return extensão aprovada, em minúsculas e sem ponto
     * @throws InvalidFileException se o nome ou a extensão forem inválidos
     */
    private String extractAllowedExtension(
            MultipartFile file,
            Set<String> allowedExtensions
    ) {
        String originalName = file.getOriginalFilename();
        String cleanName = StringUtils.cleanPath(
                originalName == null ? "" : originalName);

        if (cleanName.isBlank()) {
            throw new InvalidFileException("Nome de arquivo inválido.");
        }

        String extension = StringUtils.getFilenameExtension(cleanName);
        if (extension == null) {
            throw new InvalidFileException(
                    "O arquivo " + describe(file) + " não tem extensão.");
        }

        extension = extension.toLowerCase(Locale.ROOT);
        if (!allowedExtensions.contains(extension)) {
            throw new InvalidFileException(
                    "Tipo de arquivo não permitido em " + describe(file) + ": ." + extension
                            + ". Extensões aceitas: " + allowedExtensions);
        }

        return extension;
    }

    /**
     * Confere se o conteúdo real do arquivo corresponde à extensão informada.
     *
     * <ul>
     *   <li>Arquivos binários (jpg, png, gif, pdf): os primeiros bytes devem coincidir com
     *       a assinatura do formato.</li>
     *   <li>Arquivos de texto (txt, csv): os primeiros bytes não podem conter byte nulo,
     *       típico de arquivos binários.</li>
     * </ul>
     *
     * @param file arquivo enviado
     * @param extension extensão aprovada
     * @throws InvalidFileException se o conteúdo não corresponder à extensão
     */
    private void validateContentMatchesExtension(
            MultipartFile file,
            String extension
    ) {
        byte[] header = readHeader(file);

        boolean valid = TEXT_EXTENSIONS.contains(extension)
                ? isPlainText(header)
                : startsWithAnySignature(header, SIGNATURES.get(extension));

        if (!valid) {
            throw new InvalidFileException(
                    "O conteúdo do arquivo " + describe(file)
                            + " não corresponde à extensão ." + extension + ".");
        }
    }

    /**
     * Lê apenas o início do arquivo para a verificação de conteúdo.
     *
     * @param file arquivo enviado
     * @return cabeçalho com até {@link #HEADER_SIZE} bytes
     * @throws FileStorageException se não for possível ler o arquivo
     */
    private byte[] readHeader(MultipartFile file) {
        try (InputStream inputStream = file.getInputStream()) {
            return inputStream.readNBytes(HEADER_SIZE);
        } catch (IOException exception) {
            throw new FileStorageException(
                    "Não foi possível ler o arquivo para validação. Tente novamente.",
                    exception);
        }
    }

    /**
     * Verifica se o cabeçalho começa com alguma das assinaturas informadas.
     *
     * @param header bytes iniciais do arquivo
     * @param signatures assinaturas aceitas para a extensão
     * @return {@code true} se alguma assinatura corresponder ao cabeçalho
     */
    private boolean startsWithAnySignature(
            byte[] header,
            List<byte[]> signatures
    ) {
        return signatures != null
                && signatures.stream().anyMatch(signature ->
                header.length >= signature.length
                        && Arrays.equals(
                        header,
                        0,
                        signature.length,
                        signature,
                        0,
                        signature.length));
    }

    /**
     * Considera texto puro o conteúdo que não possui byte nulo no cabeçalho.
     *
     * @param header bytes iniciais do arquivo
     * @return {@code true} se não houver byte nulo
     */
    private boolean isPlainText(byte[] header) {
        for (byte value : header) {
            if (value == 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * Monta o caminho completo e garante que o arquivo ficará diretamente dentro
     * do diretório de upload.
     *
     * @param storedFileName nome do arquivo
     * @return caminho normalizado para o arquivo
     * @throws InvalidFileException se o caminho estiver fora do diretório de upload
     */
    private Path resolveTargetPath(String storedFileName) {
        if (storedFileName == null || storedFileName.isBlank()) {
            throw new InvalidFileException("Nome de arquivo inválido.");
        }

        Path target;
        try {
            target = uploadDir.resolve(storedFileName).normalize();
        } catch (InvalidPathException exception) {
            // Nome com caractere inválido para o sistema de arquivos (ex.: byte nulo).
            throw new InvalidFileException("Nome de arquivo inválido.");
        }

        if (!uploadDir.equals(target.getParent())) {
            throw new InvalidFileException("Caminho de arquivo inválido.");
        }

        return target;
    }

    /**
     * Copia o conteúdo para o destino.
     *
     * <p>Não usa {@code REPLACE_EXISTING}: como o nome é um UUID, uma colisão é praticamente
     * impossível e, se acontecer, é melhor falhar do que sobrescrever um arquivo existente.</p>
     *
     * <p>Se a cópia falhar no meio (disco cheio, conexão interrompida), o arquivo parcial
     * deixado no destino é apagado. A exceção é {@link FileAlreadyExistsException}: nesse caso
     * o arquivo no destino pertence a outro upload e não pode ser removido.</p>
     *
     * @param file arquivo recebido
     * @param target caminho de destino
     * @throws FileStorageException se não for possível gravar o arquivo
     */
    private void copyToTarget(MultipartFile file, Path target) {
        try (InputStream inputStream = file.getInputStream()) {
            Files.copy(inputStream, target);
        } catch (IOException exception) {
            if (!(exception instanceof FileAlreadyExistsException)) {
                deleteQuietly(target);
            }
            throw new FileStorageException(
                    "Não foi possível salvar o arquivo. Por favor, tente novamente.",
                    exception);
        }
    }

    /**
     * Apaga um arquivo sem lançar exceção.
     *
     * <p>Usado na limpeza após uma falha de gravação (em {@link #copyToTarget} e em
     * {@link #storeFiles(MultipartFile[])}). Nesse caso, a exceção original é preservada.</p>
     *
     * @param path caminho do arquivo a apagar
     */
    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // Preserva a exceção original que causou a limpeza.
        }
    }

    /**
     * Devolve o nome do arquivo entre aspas para uso nas mensagens de erro.
     *
     * <p>O nome só é exibido na mensagem; nunca é usado para montar o caminho no disco.</p>
     *
     * @param file arquivo recebido
     * @return nome limpo ou indicação de que não havia nome disponível
     */
    private String describe(MultipartFile file) {
        if (file == null || file.getOriginalFilename() == null) {
            return "(sem nome)";
        }

        return "'" + StringUtils.cleanPath(file.getOriginalFilename()) + "'";
    }

    // ---------------------------------------------------------------------
    // Utilitários para montar as assinaturas
    // ---------------------------------------------------------------------

    /**
     * Converte valores inteiros (0x00 a 0xFF) em um array de bytes.
     *
     * @param values valores a converter
     * @return array de bytes correspondente
     */
    private static byte[] bytes(int... values) {
        byte[] result = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = (byte) values[i];
        }
        return result;
    }

    /**
     * Converte um texto ASCII em array de bytes.
     *
     * @param text texto a converter
     * @return bytes do texto em ASCII
     */
    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }
}


/*

 * Para um fluxo que precise de limite específico, a chamada ficará assim
     fileStorageService.storeFile(
            file,
            FileStorageService.IMAGE_EXTENSIONS,
            maxImageSizeBytes
    );
    * O limite precisa ser fornecido pelo service chamador em bytes.
 */