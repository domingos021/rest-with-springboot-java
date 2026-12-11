package com.dinisjovete.restwithspringbootjava.controllers.email;

import com.dinisjovete.restwithspringbootjava.config.mediatypes.CustomMediaType;
import com.dinisjovete.restwithspringbootjava.data.dto.email.EmailAttachmentRequestDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.email.EmailRequestDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.email.EmailResponseDTO;
import com.dinisjovete.restwithspringbootjava.services.email.EmailService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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

    private final EmailService service;

    public EmailController(EmailService service) {
        this.service = service;
    }

    // ---------------------------------------------------------------------
    // POST /email/v1 - e-mail simples
    // Exemplo: POST http://localhost:8080/email/v1
    // Content-Type: application/json
    // ---------------------------------------------------------------------
    /*
     * Requisição:
     * {
     *     "to": ["ana@exemplo.com", "joao@exemplo.com"],
     *     "subject": "Teste",
     *     "body": "Olá!"
     * }
     *
     * "to" é uma lista: aceita um ou vários destinatários (máximo 50).
     * "subject" e "body" são obrigatórios.
     *
     * A validação acontece no @Valid, ANTES de chegar ao service:
     * se faltar algum campo, o Spring lança MethodArgumentNotValidException
     * e o service nem é chamado.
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
            }
    )
    public EmailResponseDTO sendEmail(
            @Valid @RequestBody EmailRequestDTO dto
    ) {
        // O DTO agora é uma classe (não mais record): os dados saem pelos getters.
        service.enviarSimples(
                dto.getTo(),
                dto.getSubject(),
                dto.getBody()
        );

        return new EmailResponseDTO("E-mail enviado com sucesso.");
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
     *   to        Text    ana@exemplo.com    sim (repita a chave para mais destinatários)
     *   subject   Text    Relatório          sim
     *   body      Text    Segue em anexo.    sim
     *   file      File    relatorio.pdf      sim
     *
     * Não adicione o cabeçalho Content-Type manualmente: o Postman gera o
     * multipart/form-data com o boundary sozinho.
     *
     * A validação acontece no @Valid, ANTES de chegar ao service, como na
     * rota simples. Aqui o DTO é preenchido pelo @ModelAttribute (form-data),
     * não pelo @RequestBody (JSON).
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
            }
    )
    public EmailResponseDTO sendEmailWithAttachment(
            @Valid @ModelAttribute EmailAttachmentRequestDTO request
    ) {
        // O DTO agora é uma classe (não mais record): os dados saem pelos getters.
        service.enviarComAnexo(
                request.getTo(),
                request.getSubject(),
                request.getBody(),
                request.getFile()
        );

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
 *     "to": ["ana@exemplo.com"],
 *     "subject": "Teste simples",
 *     "body": "Olá! Enviado pela minha API."
 * }
 *
 * Campos:
 * - to      : obrigatório; lista com 1 a 50 destinatários válidos (até 254 caracteres cada)
 * - subject : obrigatório; até 200 caracteres, sem quebra de linha
 * - body    : obrigatório; até 10.000 caracteres
 *
 * Resposta (200 OK):
 * {
 *     "message": "E-mail enviado."
 * }
 *
 * Erros:
 * - 400: destinatário, assunto ou mensagem ausentes, em branco ou inválidos
 * - 500: falha no envio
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
 *   to        Text    ana@exemplo.com                 sim (repita para vários)
 *   subject   Text    Teste com imagem                sim
 *   body      Text    Olá! Enviado pela minha API.    sim
 *   file      File    foto.jpg                        sim
 *
 * Esta rota não recebe JSON: cada campo é uma linha do form-data.
 * Extensões aceitas: jpg, jpeg, png, gif, pdf, txt e csv.
 * Mesmos limites da rota simples: subject até 200 caracteres (sem quebra
 * de linha) e body até 10.000 caracteres.
 *
 * Resposta (200 OK):
 * {
 *     "message": "E-mail com anexo enviado."
 * }
 *
 * Erros:
 * - 400: campo ausente, destinatário inválido ou arquivo inválido
 * - 413: arquivo acima do limite multipart
 * - 500: falha ao armazenar o arquivo ou ao enviar o e-mail
 */

/*
 * ============================================================================
 * PENDÊNCIAS DO MÓDULO DE E-MAIL
 * ============================================================================
 * Situação atual: envio simples e com anexo funcionando (testado no Postman).
 *
 * ANTES DE PUBLICAR
 * [ ] Exigir autenticação nas rotas /email/**
 * [ ] Limitar a quantidade de envios por usuário (rate limit)
 *
 * RECOMENDADO
 * [x] Responder 400 (e não 500) para erros de validação do destinatário
 * [ ] Definir um limite de tamanho próprio para o anexo
 *     (o multipart global é 200 MB; o Gmail aceita cerca de 25 MB)
 * [ ] Criar testes automatizados do EmailService e do EmailController
 * [ ] Conferir os erros 400: destinatário vazio e arquivo não permitido
 *
 * OPCIONAL
 * [ ] Adicionar o grupo /email/** no OpenApiConfig (Swagger)
 * [ ] Enviar em segundo plano (@Async), revendo a limpeza do anexo e os erros
 * [ ] Registrar histórico de envios no banco (ex.: EmailLog)
 * ============================================================================
 */