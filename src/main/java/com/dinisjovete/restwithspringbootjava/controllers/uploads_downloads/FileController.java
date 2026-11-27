package com.dinisjovete.restwithspringbootjava.controllers.uploads_downloads;

import com.dinisjovete.restwithspringbootjava.config.mediatypes.CustomMediaType;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.upload_download.UploadFileResponseDTO;
import com.dinisjovete.restwithspringbootjava.services.upload_download.FileStorageService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.IOException;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Endpoints de upload e download de arquivos.
 *
 * <p>A documentação do Swagger fica em {@link FileControllerDocs}; aqui ficam apenas
 * as rotas, os formatos de resposta (JSON, XML ou YAML, escolhidos pelo cabeçalho Accept)
 * e a chamada ao {@link FileStorageService}.</p>
 */
@RestController
@RequestMapping("/file")
public class FileController implements FileControllerDocs {

    /** Caminho base dos endpoints; também é usado para montar a URL de download devolvida ao cliente. */
    static final String BASE_PATH = "/file";

    /** Subcaminho do download (a URL final é BASE_PATH + DOWNLOAD_PATH + nome do arquivo). */
    private static final String DOWNLOAD_PATH = "/download/";

    private final FileStorageService fileStorageService;

    public FileController(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    // ---------------------------------------------------------------------
    // POST /file/upload - upload de um arquivo
    // Exemplo: POST http://localhost:8080/file/upload
    // Content-Type: multipart/form-data; campo "file" com o arquivo
    // ---------------------------------------------------------------------

    @Override
    @PostMapping(
            value = "/upload",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = {
                    MediaType.APPLICATION_JSON_VALUE,
                    MediaType.APPLICATION_XML_VALUE,
                    CustomMediaType.APPLICATION_YAML_VALUE
            })
    /*
     * Configuração no Postman:
     * - Um arquivo: POST /file/upload; Body > form-data com a chave "file"
     *   e o tipo File.
     * - Vários arquivos: POST /file/upload-multiple; Body > form-data com
     *   uma linha por arquivo, todas com a chave "files" e o tipo File.
     * - Não adicione o cabeçalho Content-Type manualmente: o Postman gera o
     *   multipart/form-data com o boundary sozinho. Se você fixar o header à mão,
     *   o boundary some e o Spring não consegue ler os arquivos.
     */
    /*
     * @RequestParam("file"): diz ao Spring para pegar da requisição o parâmetro chamado file.
     * MultipartFile file: representa o arquivo enviado. Em geral, ele vem de um formulário com multipart/form-data.
     */
    public UploadFileResponseDTO uploadFile(@RequestParam("file") MultipartFile file) {
        /*
         * 1ª - Chama (storeFile), um método do serviço de armazenamento
         * Passa o arquivo recebido para esse serviço. (storeFile (parâmetro -> MultipartFile file))
         * Guarda em (storedFileName) o nome (tratado) usado para armazenar o arquivo
         *
         * 2ª - A partir desse ponto só precisamos do (storedFileName), a resposta do service.
         * A montagem da resposta (URL de download, tipo e tamanho) fica no método
         * buildResponse, que também é usado pelo upload múltiplo.
         */
        String storedFileName = fileStorageService.storeFile(file);

        return buildResponse(storedFileName, file);

        /*
         Resposta:
         {
                "fileName": "37314c47-2429-40c7-b617-4137ce0728be.jpg",
                "fileDownloadUri": "http://localhost:8080/file/download/37314c47-2429-40c7-b617-4137ce0728be.jpg",
                "contentType": "image/jpeg",
                "size": 393958
            }
         */
    }

    // ---------------------------------------------------------------------
    // POST /file/upload-multiple - upload de vários arquivos
    // Exemplo: POST http://localhost:8080/file/upload-multiple
    // Content-Type: multipart/form-data; campo "files" com os arquivos
    // ---------------------------------------------------------------------
    /*
     * Configuração no Postman:
     * - Um arquivo: POST /file/upload; Body > form-data com a chave "file"
     *   e o tipo File.
     * - Vários arquivos: POST /file/upload-multiple; Body > form-data com
     *   uma linha por arquivo, todas com a chave "files" e o tipo File.
     */

    @Override
    @PostMapping(
            value = "/upload-multiple",
            // Informa que o endpoint espera receber dados no formato multipart/form-data, que é o formato normalmente usado para upload de arquivos.
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = {
                    // Indica os formatos de resposta que o endpoint aceita produzir:
                    MediaType.APPLICATION_JSON_VALUE,
                    MediaType.APPLICATION_XML_VALUE,
                    CustomMediaType.APPLICATION_YAML_VALUE
            })
    //List<UploadFileResponseDTO>: o método devolve uma lista de objetos de resposta.
    public List<UploadFileResponseDTO> uploadMultipleFiles(@RequestParam("files") MultipartFile[] files) {
        // Valida e grava todos de uma vez, no modelo "tudo ou nada": se algum arquivo for inválido,
        // nenhum é salvo. Devolve os nomes salvos na mesma ordem dos arquivos recebidos.
        // (Antes, cada arquivo era salvo em sequência: se o segundo falhasse, o primeiro já estava no disco.)
        List<String> storedFileNames = fileStorageService.storeFiles(files);

        // Para cada posição i, junta o nome salvo (storedFileNames) com o arquivo original (files),
        // porque o DTO também precisa do tipo de conteúdo e do tamanho informados pelo cliente.
        // Cada chamada retorna um UploadFileResponseDTO, então a lista final tem uma resposta por arquivo.
        return IntStream.range(0, files.length)
                .mapToObj(i -> buildResponse(storedFileNames.get(i), files[i]))
                .toList();

        /*
         Resposta
         [
            {
                "fileName": "1ccdc936-9690-4575-ad09-b6a7fec6e3e3.jpg",
                "fileDownloadUri": "http://localhost:8080/file/download/1ccdc936-9690-4575-ad09-b6a7fec6e3e3.jpg",
                "contentType": "image/jpeg",
                "size": 229335
            },
            {
                "fileName": "a35b5e68-cc2a-4a35-bd5d-c0948438c2ad.jpg",
                "fileDownloadUri": "http://localhost:8080/file/download/a35b5e68-cc2a-4a35-bd5d-c0948438c2ad.jpg",
                "contentType": "image/jpeg",
                "size": 294698
            }
]
         */
    }

    // ---------------------------------------------------------------------
    // GET /file/download/{fileName} - download
    // ex:http://localhost:8080/file/download/ddc6ee30-1d1d-405e-a493-b8e33d318901.jpg
    //ex: http://localhost:8080/file/download/1ccdc936-9690-4575-ad09-b6a7fec6e3e3.jpg
    // ---------------------------------------------------------------------

    @Override
    @GetMapping(DOWNLOAD_PATH + "{fileName:.+}")
    public ResponseEntity<Resource> downloadFile(@PathVariable String fileName, HttpServletRequest request) {
        //Pede ao serviço de armazenamento para localizar o arquivo pelo nome e carregá-lo como um Resource,
        // formato que o Spring consegue devolver na resposta HTTP.
        Resource resource = fileStorageService.loadFileAsResource(fileName);

        //Começa a montar uma resposta HTTP com status 200 OK, indicando que a solicitação foi atendida.
        return ResponseEntity.ok()
                // Define o tipo de conteúdo da resposta, como image/png ou application/pdf.
                // O método resolveContentType decide esse valor com base no arquivo e na requisição.
                .contentType(resolveContentType(resource, request))
                // "attachment" força o navegador a baixar em vez de abrir/executar o conteúdo.
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(fileName).build().toString())
                // Impede o navegador de "adivinhar" outro tipo de conteúdo.
                .header("X-Content-Type-Options", "nosniff")
                .body(resource);
    }

    /**
     * Descobre o tipo do arquivo pela extensão. Se não for possível, usa o tipo genérico
     * {@code application/octet-stream} (download de bytes).
     */
    private MediaType resolveContentType(Resource resource, HttpServletRequest request) {
        try {
            String mimeType = request.getServletContext().getMimeType(resource.getFile().getAbsolutePath());
            if (mimeType != null) {
                return MediaType.parseMediaType(mimeType);
            }
        } catch (IOException ignored) {
            // Se não der para descobrir, cai no tipo genérico abaixo.
        }
        return MediaType.APPLICATION_OCTET_STREAM;
    }

    /**
     * Monta a resposta de um upload: nome salvo, URL de download, tipo de conteúdo e tamanho.
     *
     * <p>É usado tanto pelo upload individual quanto pelo múltiplo, para que as duas
     * respostas tenham sempre o mesmo formato.</p>
     *
     * @param storedFileName nome com que o arquivo foi salvo no disco (devolvido pelo service)
     * @param file           arquivo original enviado pelo cliente (fonte do tipo e do tamanho)
     */
    private UploadFileResponseDTO buildResponse(String storedFileName, MultipartFile file) {
        // Monta a URL completa de download a partir do endereço atual (ex.: http://localhost:8080/...).
        String downloadUri = ServletUriComponentsBuilder
                //Usa o endereço-base da aplicação que recebeu a requisição. Por exemplo,
                // pode começar com http://localhost:8080 ou https://meusite.com.br. O restante da URL é montado abaixo.
                .fromCurrentContextPath()

                // Acrescenta à URL os caminhos definidos nas constantes BASE_PATH e DOWNLOAD_PATH.
                //Por exemplo, se forem "/api/files/" e "/download/"(http://localhost:8080/api/files/download/), a URL final será http://localhost:8080/api/files/download/.
                .path(BASE_PATH + DOWNLOAD_PATH)

                // Acrescenta à URL o nome do arquivo armazenado. Assim, a URL aponta para aquele arquivo específico.
                //http://localhost:8080/api/files/download/{storedFileName}
                .path(storedFileName)

                // Transforma o endereço montado em uma String e guarda o resultado em downloadUri.
                .toUriString();

        return new UploadFileResponseDTO(
                storedFileName,
                downloadUri, //Inclui a URL de download que acabou de ser montada.

                // Inclui o tipo de conteúdo informado para o arquivo, como image/png ou application/pdf.
                // Esse valor pode não refletir o tipo real do arquivo, mas é o que foi enviado pelo cliente.
                file.getContentType(),
                file.getSize()); //Inclui o tamanho do arquivo, em bytes. O ) fecha a chamada ao construtor do DTO.
    }
}