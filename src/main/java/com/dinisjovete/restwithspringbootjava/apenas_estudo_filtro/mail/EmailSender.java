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
    /*
        novoEmail()
       → cria Envio
       → configura destinatário, assunto, mensagem e anexo
       → send()
       → cria MimeMessage
       → envia o e-mail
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
     *
     *   // Destinatários em lista (vindos do EmailRequestDTO)
     *   emailSender.novoEmail()
     *           .to(List.of("ana@exemplo.com", "joao@exemplo.com"))
     *           .withSubject("Teste")
     *           .withMessage("Olá!")
     *           .send(emailConfig);
     */
    public class Envio {

        private List<InternetAddress> recipients_destinatario = new ArrayList<>(); // Destinatários
        private String subject;        // Assunto do e-mail  -> recebe do service
        private String body;           // Corpo da mensagem -> recebe do service
        private File attachment;       // Arquivo a anexar (opcional)  -> recebe do service
        private String attachmentName; // Nome que o destinatário verá no anexo (opcional)

        /**
         * Criação e preenchimento do objeto Envio
         *
         * O service preenche o objeto Envio.
         *
         * novoEmail() cria um objeto Envio vazio e o devolve ao service. Depois,
         * o service chama to(), withSubject() e withMessage(). Cada método guarda
         * a informação recebida dentro desse mesmo objeto.
         *
         * Exemplo: dentro de withSubject():
         *
         *     public Envio withSubject(String subject) {
         *         this.subject = subject;
         *         return this;
         *     }
         *
         * Aqui, this.subject é o campo do objeto Envio, e subject é o valor que o
         * service passou. O return this devolve o mesmo objeto para permitir a
         * próxima chamada encadeada.
         *
         * Diagrama do fluxo:
         *
         *     service
         *       |
         *       | chama novoEmail()
         *       v
         *     EmailSender
         *       |
         *       | cria e devolve
         *       v
         *     Envio vazio
         *       ^
         *       | .to(destinatario)
         *       | .withSubject(assunto)
         *       | .withMessage(mensagem)
         *       | cada método guarda o valor no mesmo objeto
         *       |
         *     service
         *       |
         *       | chama .send()
         *       v
         *     envio do e-mail
         *
         * Resumo: novoEmail() cria o objeto; o service fornece os dados; os métodos
         * de Envio guardam esses dados no objeto.
         *
         * O construtor é privado: só o EmailSender.novoEmail() cria um Envio.
         */
        private Envio() {
        }

        // -----------------------------------------------------------------
        // Configuração (métodos fluentes)
        // Retornam o próprio objeto (this) para permitir encadear chamadas.
        // -----------------------------------------------------------------

        /**
         * Como funciona o método fluente to()
         *
         * Passo 1:
         * O service chama EmailSender.novoEmail(). Esse método cria um novo objeto
         * Envio vazio e o devolve ao service. O service não chama o construtor
         * diretamente.
         *
         * Passo 2:
         * Com o objeto Envio recebido, o service chama to(destinatario), passando
         * o endereço de e-mail como argumento.
         *
         * Passo 3:
         * O método to() recebe esse valor no parâmetro to. Em seguida,
         * getRecipients(to) processa o endereço e o resultado é guardado no campo
         * recipients_destinatario deste objeto Envio:
         *
         *     this.recipients_destinatario = getRecipients(to);
         *
         * Antes dessa chamada, recipients_destinatario estava vazio. Depois, contém
         * os destinatários processados.
         *
         * Passo 4:
         * return this devolve o mesmo objeto Envio, agora configurado com os
         * destinatários. Isso permite ao service encadear outra chamada, como
         * withSubject() ou withMessage().
         *
         * Fluxo:
         *
         *     service
         *       → chama novoEmail()
         *       → recebe um Envio vazio
         *       → chama to(destinatario)
         *       → Envio guarda os destinatários
         *       → to() devolve o mesmo Envio
         */
        public Envio to(String to) throws AddressException {
            this.recipients_destinatario = getRecipients(to);
            return this;
        }

        /**
         * Sobrecarga de to() que recebe a lista de destinatários.
         *
         * Usada quando os endereços vêm do EmailRequestDTO, que já validou
         * cada item com @Email. Mesmo assim, o InternetAddress valida de novo
         * em modo estrito (true): é a defesa interna do sender, caso algum
         * outro service o chame sem passar pelo DTO.
         *
         * Cada endereço é convertido para InternetAddress e guardado em
         * recipients_destinatario, como no to(String).
         */
        public Envio to(List<String> enderecos) throws AddressException {
            List<InternetAddress> lista = new ArrayList<>();

            // Lista nula vira lista vazia; o validar() acusa a falta de destinatário.
            if (enderecos != null) {
                for (int i = 0; i < enderecos.size(); i++) {
                    lista.add(new InternetAddress(enderecos.get(i).strip(), true));
                }
            }

            this.recipients_destinatario = lista;
            return this;
        }

        // Define o assunto do e-mail. recebe os dados diretamente do service
        public Envio withSubject(String subject) {
            this.subject = subject;
            return this;
        }

        // Define o corpo da mensagem vem do service.
        public Envio withMessage(String body_message) {
            this.body = body_message;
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

        /**
         * Envia o e-mail usando o JavaMailSender configurado pelo Spring
         * (propriedades spring.mail.*).
         *
         * O assunto e a mensagem são os valores definidos anteriormente no objeto
         * Envio por withSubject() e withMessage(). O remetente é o configurado em
         * spring.mail.username.
         *
         * Exemplo de chamada pelo service:
         * emailSender.novoEmail()
         *     .to(destinatario)
         *     .withSubject(assunto)
         *     .withMessage(mensagem)
         *     .send();
         */
        public void send() throws MessagingException {
            enviar(mailSender, from, subject, body);
        }

        /**
         * sobrecarga DO MÉTODO ACIMA
         * Envia o e-mail usando as configurações recebidas em EmailConfig
         * (propriedades email.*).
         *
         * Se o assunto ou a mensagem não tiverem sido definidos no objeto Envio,
         * este método usa os valores padrão de EmailConfig. Essas escolhas ficam em
         * variáveis locais e não alteram os campos subject e body do objeto Envio.
         *
         * TEMPORÁRIO: os padrões ainda existem porque a rota de anexo trata
         * assunto e mensagem como opcionais. Quando o EmailAttachmentRequestDTO
         * também exigir esses campos, este fallback será removido (passo 5).
         *
         * O método cria um JavaMailSender com as configurações de EmailConfig e usa
         * o username dessa configuração como remetente.
         *
         * Exemplo de chamada pelo service:
         * emailSender.novoEmail()
         *     .to(destinatario)
         *     .send(emailConfig);
         */
        public void send(EmailConfig config) throws MessagingException {
            // Usa o valor definido no Envio ou, se estiver vazio, o padrão do EmailConfig.
            String assunto = (subject == null || subject.isBlank())
                    ? config.getSubject()
                    : subject;

            String mensagem = (body == null || body.isBlank())
                    ? config.getMessage()
                    : body;

            // Garante que há assunto e mensagem, mesmo depois de consultar os padrões.
            if (assunto == null || assunto.isBlank()) {
                throw new IllegalStateException(
                        "Informe um assunto ou configure um assunto padrão em EmailConfig."
                );
            }

            if (mensagem == null || mensagem.isBlank()) {
                throw new IllegalStateException(
                        "Informe uma mensagem ou configure uma mensagem padrão em EmailConfig."
                );
            }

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