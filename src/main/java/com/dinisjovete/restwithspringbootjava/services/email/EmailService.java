package com.dinisjovete.restwithspringbootjava.services.email;

import com.dinisjovete.restwithspringbootjava.apenas_estudo_filtro.mail.EmailSender;
import com.dinisjovete.restwithspringbootjava.config.email.EmailConfig;
import com.dinisjovete.restwithspringbootjava.exception.email.EmailException;
import com.dinisjovete.restwithspringbootjava.exception.upload.FileStorageException;
import com.dinisjovete.restwithspringbootjava.services.upload_download.FileStorageService;
import jakarta.mail.MessagingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * Regras de envio de e-mail da aplicação.
 *
 * Divisão de responsabilidades:
 *   - EmailService: coordena o fluxo e traduz erros técnicos em EmailException.
 *   - EmailSender: monta e envia a mensagem.
 *   - FileStorageService: valida, salva, localiza e apaga arquivos no disco.
 *
 * As falhas de envio são registradas no log pelo handler global de exceções,
 * por isso os blocos catch daqui não repetem esse log.
 */
@Service
public class EmailService {

    private static final Logger logger = LoggerFactory.getLogger(EmailService.class);

    private final EmailSender emailSender;
    private final EmailConfig emailConfig;
    private final FileStorageService fileStorageService; // camada de upload e download

    // O Spring injeta as três dependências pelo construtor.
    /*
     * O EmailService precisa de EmailSender, EmailConfig e FileStorageService
     * para executar suas responsabilidades.
     *
     * Essas dependências são recebidas pelo construtor. Ao iniciar a aplicação,
     * o Spring localiza os beans correspondentes e os passa como argumentos
     * ao criar o EmailService.
     *
     * Depois disso, o EmailService pode usar essas dependências nos seus métodos.
     * O controller chama os métodos do EmailService, mas não precisa fornecer
     * essas dependências a cada chamada.
     * *
     * Construtor: conecta o service às dependências que ele usará.
     * Parâmetros do método: levam os dados específicos da operação do controller ao service.
     */
    public EmailService(
            EmailSender emailSender,
            EmailConfig emailConfig,
            FileStorageService fileStorageService
    ) {
        this.emailSender = emailSender;
        this.emailConfig = emailConfig;
        this.fileStorageService = fileStorageService;
    }

    /**
     * Envia um e-mail sem anexo.
     *
     * Se o assunto ou a mensagem vierem vazios, são usados os padrões do EmailConfig.
     *
     * @param to      um destinatário, ou vários separados por vírgula
     * @param subject assunto do e-mail
     * @param message corpo em texto simples
     * @throws EmailException se não for possível montar ou enviar o e-mail
     */
    public void enviarSimples(String to, String subject, String message) {
        try {
            /*
             * Aciona o método novoEmail() da classe EmailSender, que cria e retorna um objeto Envio.
             * Esse objeto permite chamar os métodos to(), withSubject(), withMessage() e send().
             *
             * Ou seja, o novoEmail() retorna o objeto Envio e, com os pontos(.), o service chama
             * os métodos desse objeto para colocar as informações do e-mail (to, subject e message).
             * O send() é o que efetivamente envia a mensagem, usando as configurações do EmailConfig.
             */
            emailSender.novoEmail()
                    .to(to)
                    .withSubject(subject)
                    .withMessage(message)
                    .send(emailConfig);
        } catch (MessagingException | MailException e) {
            throw new EmailException("Não foi possível enviar o e-mail.", e);
        }
    }

    /**
     * Envia um e-mail com um arquivo recebido por upload.
     *
     * Fluxo: salvar o arquivo, localizá-lo, enviar e apagar.
     * O arquivo no disco é temporário e é removido mesmo se o envio falhar.
     *
     * Se o arquivo for inválido (vazio, extensão ou conteúdo não permitido),
     * o FileStorageService lança InvalidFileException e nada é enviado.
     *
     * @param to      um destinatário, ou vários separados por vírgula
     * @param subject assunto do e-mail
     * @param message corpo em texto simples
     * @param file    arquivo enviado pelo cliente
     * @throws EmailException se não for possível montar ou enviar o e-mail
     */
    public void enviarComAnexo(
            String to,
            String subject,
            String message,
            MultipartFile file
    ) {
        // 1. Valida e salva o upload com um nome gerado (UUID + extensão).
        // Fica fora do try: se falhar, não há arquivo temporário para apagar.
        String storedName = fileStorageService.storeFile(file);

        try {
            // 2. Obtém o caminho completo do arquivo salvo.
            String filePath = fileStorageService.loadFileAsResource(storedName)
                    .getFile()
                    .getAbsolutePath();

            // Nome original, usado só como nome do anexo no e-mail, nunca como caminho no disco.
            // O storeFile já garantiu que ele existe e tem extensão.
            String originalName = StringUtils.getFilename(
                    StringUtils.cleanPath(file.getOriginalFilename()));

            // 3. Monta e envia o e-mail com o arquivo salvo.
            emailSender.novoEmail()
                    .to(to)
                    .withSubject(subject)
                    .withMessage(message)
                    .attach(filePath, originalName)
                    .send(emailConfig);

        } catch (MessagingException | MailException | IOException e) {
            throw new EmailException("Não foi possível enviar o e-mail com anexo.", e);
        } finally {
            // 4. Remove o arquivo temporário, com sucesso ou falha no envio.
            apagarAnexoTemporario(storedName);
        }
    }

    /*
     * Uma falha na limpeza gera apenas um aviso: ela não deve transformar um envio
     * bem-sucedido em erro nem esconder a exceção original do envio.
     */
    private void apagarAnexoTemporario(String storedName) {
        try {
            fileStorageService.deleteFile(storedName);
        } catch (FileStorageException e) {
            logger.warn("Não foi possível apagar o anexo temporário: {}", storedName, e);
        }
    }
}