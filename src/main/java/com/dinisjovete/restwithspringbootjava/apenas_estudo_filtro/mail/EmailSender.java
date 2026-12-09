package com.dinisjovete.restwithspringbootjava.apenas_estudo_filtro.mail;

import com.dinisjovete.restwithspringbootjava.config.email.EmailConfig;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

/**
 * Componente responsável por montar e enviar e-mails.
 *
 * É um singleton (uma única instância na aplicação), por isso guarda apenas
 * dependências e configurações que não mudam. Os dados de cada e-mail ficam
 * na classe interna {@link Envio}.
 */
@Component
public class EmailSender {

    private static final Logger logger = LoggerFactory.getLogger(EmailSender.class);

    private final JavaMailSender mailSender; // Sender configurado em spring.mail.*
    private final String from;               // Endereço do remetente (spring.mail.username)

    // =====================================================================
    // Construtor e criação de envios
    // =====================================================================

    /*
     * O Spring chama este construtor na inicialização da aplicação:
     *   - mailSender: recebe o bean JavaMailSender;
     *   - from: recebe o valor da propriedade "spring.mail.username".
     */
    public EmailSender(
            JavaMailSender mailSender,
            @Value("${spring.mail.username}") String from
    ) {
        this.mailSender = mailSender;
        this.from = from;
    }

    /**
     * Cria um novo objeto Envio, independente dos demais.
     *
     * O método não recebe os dados do e-mail. Ele retorna um Envio vazio,
     * que o service configura depois, passando destinatário, assunto e mensagem
     * pelos métodos to(), withSubject() e withMessage(). Por fim, send()
     * realiza o envio.
     */
    public Envio novoEmail() {
        return new Envio();
    }

    // =====================================================================
    // Classe interna: dados e envio de UM e-mail
    // =====================================================================

    /*
     * POR QUE EXISTE UMA CLASSE DENTRO DA OUTRA?
     *
     * Como o EmailSender é compartilhado por toda a aplicação, guardar nele os
     * dados do e-mail permitiria que duas requisições simultâneas misturassem
     * destinatários, textos e anexos.
     *
     * Por isso as responsabilidades são separadas:
     *   - EmailSender: o que é fixo (mailSender e from);
     *   - Envio: o que muda a cada e-mail (um objeto novo por novoEmail()).
     *
     * Envio não é static: cada objeto fica ligado ao EmailSender que o criou,
     * e por isso consegue usar mailSender, from e logger.
     *
     * Atenção: não guarde um Envio em atributo nem o reutilize ou compartilhe
     * entre requisições, senão o mesmo problema volta.
     *
     * Exemplos de uso:
     *
     *   // Usa spring.mail.*
     *   emailSender.novoEmail()
     *           .to("ana@exemplo.com,joao@exemplo.com")
     *           .withSubject("Teste")
     *           .withMessage("Olá!")
     *           .attach("/caminho/arquivo.pdf")
     *           .send();
     *
     *   // Usa email.* (servidor, credenciais, assunto e mensagem padrão)
     *   emailSender.novoEmail()
     *           .to("ana@exemplo.com")
     *           .attach("/caminho/3f2a9c.pdf", "relatorio.pdf")
     *           .send(emailConfig);
     */
    public class Envio {

        private List<InternetAddress> recipients_destinatario = new ArrayList<>(); // Destinatários
        private String subject;        // Assunto do e-mail
        private String body;           // Corpo da mensagem
        private File attachment;       // Arquivo a anexar (opcional)
        private String attachmentName; // Nome que o destinatário verá no anexo (opcional)

        // Construtor privado: um envio só pode ser criado por novoEmail().
        private Envio() {
        }

        // -----------------------------------------------------------------
        // Configuração (métodos fluentes)
        // Retornam o próprio objeto (this) para permitir encadear chamadas.
        // -----------------------------------------------------------------

        // Define os destinatários: um e-mail ou vários separados por vírgula.
        // Lança AddressException se algum endereço for inválido.
        public Envio to(String to) throws AddressException {
            this.recipients_destinatario = getRecipients(to);
            return this;
        }

        // Define o assunto do e-mail.
        public Envio withSubject(String subject) {
            this.subject = subject;
            return this;
        }

        // Define o corpo da mensagem.
        public Envio withMessage(String body) {
            this.body = body;
            return this;
        }

        // Anexa um arquivo mantendo o nome que ele tem no disco.
        public Envio attach(String filePath) {
            return attach(filePath, null);
        }

        // Anexa um arquivo exibindo outro nome no e-mail.
        // Útil quando o arquivo foi salvo no disco com um nome gerado (UUID).
        public Envio attach(String filePath, String fileName) {
            this.attachment = new File(filePath);
            this.attachmentName = fileName;
            return this;
        }

        // -----------------------------------------------------------------
        // Envio
        // -----------------------------------------------------------------

        // Envia usando o JavaMailSender do Spring (spring.mail.*).
        public void send() throws MessagingException {
            enviar(mailSender, from, subject, body);
        }

        // Envia usando as propriedades email.* (EmailConfig).
        // Se o assunto ou a mensagem não forem informados, usa os padrões da config.
        public void send(EmailConfig config) throws MessagingException {
            // Variáveis locais: não alteram o estado do Envio.
            String assunto = (subject == null || subject.isBlank()) ? config.getSubject() : subject;
            String mensagem = (body == null || body.isBlank()) ? config.getMessage() : body;

            enviar(criarSender(config), config.getUsername(), assunto, mensagem);
        }

        // -----------------------------------------------------------------
        // Métodos auxiliares
        // -----------------------------------------------------------------

        // Monta um JavaMailSender próprio com os dados do EmailConfig.
        private JavaMailSender criarSender(EmailConfig config) {
            JavaMailSenderImpl sender = new JavaMailSenderImpl();
            sender.setHost(config.getHost());
            sender.setPort(config.getPort());
            sender.setUsername(config.getUsername());
            sender.setPassword(config.getPassword());
            sender.setDefaultEncoding("UTF-8");

            // Propriedades do protocolo SMTP (porta 587 usa STARTTLS).
            Properties props = sender.getJavaMailProperties();
            props.put("mail.transport.protocol", "smtp");
            props.put("mail.smtp.auth", "true");
            props.put("mail.smtp.starttls.enable", "true");

            // Limites de espera em milissegundos: evitam que a requisição fique presa.
            props.put("mail.smtp.connectiontimeout", "5000");
            props.put("mail.smtp.timeout", "5000");
            props.put("mail.smtp.writetimeout", "5000");

            return sender;
        }

        // Converte "a@x.com,b@y.com" em uma lista de InternetAddress.
        // O parse separa pela vírgula, ignora espaços e valida o formato.
        private List<InternetAddress> getRecipients(String to) throws AddressException {
            if (to == null || to.isBlank()) {
                return new ArrayList<>();
            }
            return new ArrayList<>(Arrays.asList(InternetAddress.parse(to.strip())));
        }

        // Verifica os dados obrigatórios e o anexo antes de montar a mensagem.
        private void validar(String assunto, String mensagem) {
            if (recipients_destinatario.isEmpty()) {
                throw new IllegalStateException("Pelo menos um destinatário é obrigatório.");
            }
            if (assunto == null || assunto.isBlank()) {
                throw new IllegalStateException("O assunto do e-mail é obrigatório.");
            }
            if (mensagem == null || mensagem.isBlank()) {
                throw new IllegalStateException("O corpo do e-mail é obrigatório.");
            }
            // Se houver anexo, o arquivo precisa existir e poder ser lido.
            if (attachment != null && (!attachment.isFile() || !attachment.canRead())) {
                throw new IllegalStateException(
                        "O arquivo anexado não existe ou não pode ser lido: "
                                + attachment.getName());
            }
        }

        // Monta a mensagem e envia. Os dois send() usam este método.
        private void enviar(
                JavaMailSender sender,
                String remetente,
                String assunto,
                String mensagem
        ) throws MessagingException {
            validar(assunto, mensagem);

            MimeMessage message = sender.createMimeMessage();

            // true = multipart (necessário para anexos); UTF-8 = codificação do texto.
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(remetente);
            helper.setTo(recipients_destinatario.toArray(new InternetAddress[0]));
            helper.setSubject(assunto);
            helper.setText(mensagem, false); // false = texto simples, não HTML

            if (attachment != null) {
                String nome = (attachmentName == null || attachmentName.isBlank())
                        ? attachment.getName()
                        : attachmentName;
                helper.addAttachment(nome, attachment);
            }

            sender.send(message);
            logger.info("E-mail enviado com sucesso!");
        }
    }
}