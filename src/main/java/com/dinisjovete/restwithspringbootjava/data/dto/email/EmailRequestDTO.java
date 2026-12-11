package com.dinisjovete.restwithspringbootjava.data.dto.email;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * DTO de ENTRADA para envio de e-mail.
 *
 * Representa o contrato da API: o que o cliente precisa mandar para enviar
 * um e-mail. A validação acontece aqui, na fronteira da aplicação:
 *   - o controller recebe com @Valid;
 *   - se algum campo for inválido, o Spring lança MethodArgumentNotValidException
 *     antes de chamar o service;
 *   - o handler global transforma isso em 400 Bad Request, indicando o campo.
 *
 * Por isso o service e o EmailSender já recebem dados validados e não repetem
 * as regras de campo obrigatório.
 *
 * As regras são as mesmas do EmailAttachmentRequestDTO: as duas rotas
 * seguem o mesmo contrato.
 *
 * Não tem id nem HATEOAS: não é um recurso salvo no banco, é só um pedido de envio.
 */
@JsonPropertyOrder({"to", "subject", "body"})
public class EmailRequestDTO implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;

        /*
         * Destinatários como LISTA, e não como "a@x.com,b@y.com".
         *
         * Na vida real, a API recebe uma estrutura clara em vez de uma String
         * que precisa ser quebrada na vírgula. Assim o Bean Validation consegue
         * validar CADA endereço:
         *   - @NotEmpty: a lista precisa ter pelo menos um item;
         *   - @NotBlank e @Email em cada elemento: nenhum vazio ou mal formatado;
         *   - @Size(max = 254) em cada elemento: limite de um endereço (RFC 5321);
         *   - @Size(max = 50) na lista: evita que alguém use a API para envio em massa.
         */
        @JsonProperty("to")
        @NotEmpty(message = "Informe pelo menos um destinatário.")
        @Size(max = 50, message = "Máximo de 50 destinatários por envio.")
        private List<
                @NotBlank(message = "Destinatário não pode ser vazio.")
                @Email(message = "Informe um endereço de e-mail válido.")
                @Size(max = 254, message = "O destinatário deve ter no máximo 254 caracteres.")
                        String> to = new ArrayList<>();

        /*
         * Assunto obrigatório, em uma única linha.
         *
         * O @Pattern bloqueia \r e \n: o assunto vira um CABEÇALHO do e-mail, e uma
         * quebra de linha permitiria injetar cabeçalhos extras (ex.: "Bcc: ..."),
         * copiando a mensagem para terceiros. Isso se chama header injection.
         *
         * O limite de tamanho evita textos gigantes no cabeçalho do e-mail.
         */
        @JsonProperty("subject")
        @NotBlank(message = "O assunto é obrigatório.")
        @Size(max = 200, message = "O assunto deve ter no máximo 200 caracteres.")
        @Pattern(
                regexp = "^[^\\r\\n]*$",
                message = "O assunto não pode conter quebras de linha."
        )
        private String subject;

        // Corpo obrigatório, em texto simples. Aqui quebras de linha são normais.
        @JsonProperty("body")
        @NotBlank(message = "A mensagem é obrigatória.")
        @Size(max = 10_000, message = "A mensagem deve ter no máximo 10.000 caracteres.")
        private String body;

        public EmailRequestDTO() {
        }

        // =====================================================================
        // Getters e Setters
        // =====================================================================

        public List<String> getTo() {
                return to;
        }

        public void setTo(List<String> to) {
                this.to = to;
        }

        public String getSubject() {
                return subject;
        }

        public void setSubject(String subject) {
                this.subject = subject;
        }

        public String getBody() {
                return body;
        }

        public void setBody(String body) {
                this.body = body;
        }

        // =====================================================================
        // equals e hashCode
        // Sem id, a comparação usa todos os campos.
        // =====================================================================

        @Override
        public boolean equals(Object o) {
                if (this == o) return true;
                if (!(o instanceof EmailRequestDTO that)) return false;
                return Objects.equals(to, that.to)
                        && Objects.equals(subject, that.subject)
                        && Objects.equals(body, that.body);
        }

        @Override
        public int hashCode() {
                return Objects.hash(to, subject, body);
        }
}

/*
 * Exemplo de JSON de entrada:
 *
 * {
 *   "to": ["ana@exemplo.com", "joao@exemplo.com"],
 *   "subject": "Relatório mensal",
 *   "body": "Olá! Segue o relatório do mês."
 * }
 *
 * Exemplo de resposta 400 se faltar o assunto (formato definido no handler global):
 *
 * {
 *   "timestamp": "2026-12-10T17:10:00",
 *   "status": 400,
 *   "errors": { "subject": "O assunto é obrigatório." }
 * }
 */