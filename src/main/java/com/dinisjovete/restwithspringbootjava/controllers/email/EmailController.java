package com.dinisjovete.restwithspringbootjava.controllers.email;

import com.dinisjovete.restwithspringbootjava.config.mediatypes.CustomMediaType;
import com.dinisjovete.restwithspringbootjava.data.dto.email.EmailRequestDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.email.EmailResponseDTO;
import com.dinisjovete.restwithspringbootjava.services.email.EmailService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * Endpoints de envio de e-mail.
 *
 * <p>A documentação do Swagger fica em {@link EmailControllerDocs}; aqui ficam apenas
 * as rotas, os formatos de resposta (JSON, XML ou YAML, escolhidos pelo cabeçalho Accept)
 * e a chamada ao {@link EmailService}.</p>
 */
@RestController
@RequestMapping(EmailController.BASE_PATH)
public class EmailController implements EmailControllerDocs {

    /** Caminho base dos endpoints. */
    static final String BASE_PATH = "/email/v1";

    private final EmailService emailService;

    public EmailController(EmailService emailService) {
        this.emailService = emailService;
    }

    // ---------------------------------------------------------------------
    // POST /email/v1 - e-mail simples
    // Exemplo: POST http://localhost:8080/email/v1
    // Content-Type: application/json
    // ---------------------------------------------------------------------
    /*
     * Requisição:
     * {
     *     "to": "ana@exemplo.com,joao@exemplo.com",
     *     "subject": "Teste",
     *     "message": "Olá!"
     * }
     *
     * "to" aceita um destinatário ou vários separados por vírgula.
     * "subject" e "message" são opcionais.
     *
     * Resposta (200):
     * {
     *     "message": "E-mail enviado."
     * }
     */
    @Override
    @PostMapping(
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = {
                    MediaType.APPLICATION_JSON_VALUE,
                    MediaType.APPLICATION_XML_VALUE,
                    CustomMediaType.APPLICATION_YAML_VALUE
            })
    public EmailResponseDTO sendEmail(@Valid @RequestBody EmailRequestDTO request) {
        emailService.enviarSimples(request.to(), request.subject(), request.message());
        return new EmailResponseDTO("E-mail enviado.");
    }

    // ---------------------------------------------------------------------
    // POST /email/v1/attachment - e-mail com anexo
    // Exemplo: POST http://localhost:8080/email/v1/attachment
    // Content-Type: multipart/form-data
    // ---------------------------------------------------------------------
    /*
     * Configuração no Postman: Body > form-data
     *
     *   KEY       TYPE    VALUE              OBRIGATÓRIO
     *   to        Text    ana@exemplo.com    sim
     *   subject   Text    Relatório          não
     *   message   Text    Segue em anexo.    não
     *   file      File    relatorio.pdf      sim
     *
     * Não adicione o cabeçalho Content-Type manualmente: o Postman gera o
     * multipart/form-data com o boundary sozinho.
     *
     * Resposta (200):
     * {
     *     "message": "E-mail com anexo enviado."
     * }
     */
    @Override
    @PostMapping(
            value = "/attachment",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = {
                    MediaType.APPLICATION_JSON_VALUE,
                    MediaType.APPLICATION_XML_VALUE,
                    CustomMediaType.APPLICATION_YAML_VALUE
            })
    public EmailResponseDTO sendEmailWithAttachment(
            @RequestParam("to") String to,
            @RequestParam(value = "subject", required = false) String subject,
            @RequestParam(value = "message", required = false) String message,
            @RequestParam("file") MultipartFile file
    ) {
        // O parâmetro pode chegar presente, mas em branco.
        if (to.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O destinatário é obrigatório.");
        }

        emailService.enviarComAnexo(to, subject, message, file);
        return new EmailResponseDTO("E-mail com anexo enviado.");
    }
}


// ---------------------------------------------------------------------
// POST /email/v1 - e-mail simples
// URL: http://localhost:8080/email/v1
// ---------------------------------------------------------------------
/*
 * Configuração no Postman:
 * - Método: POST
 * - Headers: Accept = application/json
 * - Body: raw > JSON (o Postman define o Content-Type sozinho)
 *
 * Requisição:
 * {
 *     "to": "ana@exemplo.com",
 *     "subject": "Teste simples",
 *     "message": "Olá! Enviado pela minha API."
 * }
 *
 * Campos:
 * - to      : obrigatório; vários destinatários separados por vírgula
 * - subject : opcional (padrão: email.subject)
 * - message : opcional (padrão: email.message)
 *
 * Resposta (200 OK):
 * {
 *     "message": "E-mail enviado."
 * }
 *
 * Erros:
 * - 400: destinatário ausente ou em branco
 * - 500: falha no envio (inclui endereço mal formatado)
 */



// ---------------------------------------------------------------------
// POST /email/v1/attachment - e-mail com anexo
// URL: http://localhost:8080/email/v1/attachment
// ---------------------------------------------------------------------
/*
 * Configuração no Postman:
 * - Método: POST
 * - Headers: Accept = application/json
 *   (NÃO adicione Content-Type: o Postman gera o boundary sozinho)
 * - Body: form-data
 *
 *   KEY       TYPE    VALUE                           OBRIGATÓRIO
 *   to        Text    ana@exemplo.com                 sim
 *   subject   Text    Teste com imagem                não
 *   message   Text    Olá! Enviado pela minha API.    não
 *   file      File    foto.jpg                        sim
 *
 * Esta rota não recebe JSON: cada campo é uma linha do form-data.
 * Extensões aceitas: jpg, jpeg, png, gif, pdf, txt e csv.
 *
 * Resposta (200 OK):
 * {
 *     "message": "E-mail com anexo enviado."
 * }
 *
 * Erros:
 * - 400: campo ausente, destinatário em branco ou arquivo inválido
 * - 413: arquivo acima do limite multipart
 * - 500: falha ao armazenar o arquivo ou ao enviar o e-mail
 */