package com.dinisjovete.restwithspringbootjava.data.dto.email;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

/**
 * DTO de ENTRADA para envio de e-mail COM ANEXO.
 *
 * Segue o mesmo contrato do EmailRequestDTO (to em lista, subject e body
 * obrigatórios), mais o arquivo.
 *
 * DIFERENÇA IMPORTANTE: esta rota recebe multipart/form-data, não JSON.
 *   - O controller usa @ModelAttribute (e não @RequestBody);
 *   - o Spring preenche o objeto chamando os SETTERS, um para cada campo do form;
 *   - por isso não há @JsonProperty aqui: o Jackson não participa.
 *
 * A validação funciona igual: @Valid no controller e, se algum campo for
 * inválido, o Spring lança MethodArgumentNotValidException antes do service.
 *
 * Não implementa Serializable: MultipartFile não é serializável, e este
 * objeto nunca é gravado nem enviado pela rede. Ele só existe durante a requisição.
 *
 * A validação do CONTEÚDO do arquivo (vazio, extensão, tipo real) continua
 * no FileStorageService. Aqui só garantimos que ele foi enviado.
 */
public class EmailAttachmentRequestDTO {

        /*
         * Destinatários em lista, como no EmailRequestDTO.
         *
         * No form-data, o Postman aceita duas formas, e o Spring converte ambas
         * para List<String>:
         *   - repetir a chave:  to = ana@exemplo.com  |  to = joao@exemplo.com
         *   - vírgula:          to = ana@exemplo.com,joao@exemplo.com
         *
         * Regras de cada endereço:
         *   - @NotBlank: nenhum vazio;
         *   - @Email: formato válido;
         *   - @Size(max = 254): limite de um endereço de e-mail (RFC 5321).
         */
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
         */
        @NotBlank(message = "O assunto é obrigatório.")
        @Size(max = 200, message = "O assunto deve ter no máximo 200 caracteres.")
        @Pattern(
                regexp = "^[^\\r\\n]*$",
                message = "O assunto não pode conter quebras de linha."
        )
        private String subject;

        // Corpo obrigatório, em texto simples. Aqui quebras de linha são normais.
        @NotBlank(message = "A mensagem é obrigatória.")
        @Size(max = 10_000, message = "A mensagem deve ter no máximo 10.000 caracteres.")
        private String body;

        // Arquivo obrigatório. Sem ele, esta rota não faz sentido (use /email/v1).
        @NotNull(message = "O arquivo é obrigatório.")
        private MultipartFile file;

        public EmailAttachmentRequestDTO() {
        }

        // =====================================================================
        // Getters e Setters
        // Os setters são obrigatórios: é por eles que o @ModelAttribute preenche o objeto.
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

        public MultipartFile getFile() {
                return file;
        }

        public void setFile(MultipartFile file) {
                this.file = file;
        }
}

/*
 * Exemplo de requisição (Postman > Body > form-data):
 *
 *   KEY       TYPE    VALUE
 *   to        Text    ana@exemplo.com
 *   to        Text    joao@exemplo.com        (opcional: segundo destinatário)
 *   subject   Text    Relatório mensal
 *   body      Text    Segue o relatório em anexo.
 *   file      File    relatorio.pdf
 *
 * Sem equals/hashCode: o objeto não é comparado nem guardado em coleções,
 * e MultipartFile não tem igualdade por conteúdo.
 */