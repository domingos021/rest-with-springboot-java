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
import java.util.List;

/**
 * Regras de envio de e-mail da aplicação.
 * <p>
 * Divisão de responsabilidades:
 * - EmailService: coordena o fluxo e traduz erros técnicos em EmailException.
 * - EmailSender: monta e envia a mensagem.
 * - FileStorageService: valida, salva, localiza e apaga arquivos no disco.
 * <p>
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
     *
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
     * Os dados chegam já validados pelo EmailRequestDTO (@Valid no controller):
     * destinatários, assunto e mensagem são obrigatórios. Por isso este método
     * não repete essas checagens.
     *
     * @param to      lista de destinatários
     * @param subject assunto do e-mail
     * @param body_message corpo em texto simples
     * @throws EmailException se o servidor de e-mail falhar (autenticação, conexão ou envio)
     */
    public void enviarSimples(List<String> to, String subject, String body_message) {
        try {
            /*
             * Chama novoEmail() de EmailSender, que cria e devolve um objeto Envio.
             * O service passa os dados aos métodos desse objeto:
             * to(), withSubject() e withMessage().
             *
             * send(emailConfig) efetivamente envia a mensagem usando EmailConfig.
             */
            emailSender.novoEmail()               // recebe um Envio vazio
                    .to(to)                       // define os destinatários (lista) métodos do Envio()
                    .withSubject(subject)         // define o assunto
                    .withMessage(body_message)         // define o texto
                    .send(emailConfig);           // envia usando EmailConfig

        } catch (MessagingException | MailException e) {
            /*
             * Só falhas do servidor de e-mail viram EmailException (503 no handler).
             *
             * IllegalStateException NÃO é capturada aqui: com a validação nos DTOs,
             * ela só acontece se o código chamar o sender sem os dados obrigatórios,
             * ou seja, um BUG. Ela segue para o handler genérico (500 + log), que é
             * onde defeito de código deve aparecer, e não como "serviço indisponível".
             */
            throw new EmailException("Não foi possível enviar o e-mail.", e);
        }
    }

    /**
     * Envia um e-mail com um arquivo recebido por upload.
     * <p>
     * Fluxo: salvar o arquivo, localizá-lo, enviar e apagar.
     * O arquivo no disco é temporário e é removido mesmo se o envio falhar.
     * <p>
     * Os dados chegam já validados pelo EmailAttachmentRequestDTO (@Valid no
     * controller). Se o arquivo for inválido (vazio, extensão ou conteúdo não
     * permitido), o FileStorageService lança InvalidFileException e nada é enviado.
     *
     * @param to      lista de destinatários
     * @param subject assunto do e-mail
     * @param message corpo em texto simples
     * @param file    arquivo enviado pelo cliente
     * @throws EmailException se o servidor de e-mail falhar (autenticação, conexão ou envio)
     */
    public void enviarComAnexo(
            List<String> to,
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
                    .to(to)                       // define os destinatários (lista)
                    .withSubject(subject)
                    .withMessage(message)
                    .attach(filePath, originalName)
                    .send(emailConfig);

        } catch (MessagingException | MailException | IOException e) {
            /*
             * Mesma regra do enviarSimples: IllegalStateException (bug de código)
             * não é capturada e vai para o handler genérico (500 + log).
             *
             * PENDÊNCIA: o IOException vem do getFile() (falha ao ler o arquivo no
             * disco), e não do servidor de e-mail. O ideal é ele virar
             * FileStorageException (500) em vez de EmailException (503).
             * Caso raro, pois o arquivo acabou de ser salvo.
             */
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