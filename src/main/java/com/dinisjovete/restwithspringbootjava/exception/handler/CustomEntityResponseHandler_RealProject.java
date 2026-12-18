package com.dinisjovete.restwithspringbootjava.exception.handler;

import com.dinisjovete.restwithspringbootjava.exception.ExceptionResponse;
import com.dinisjovete.restwithspringbootjava.exception.ResourceConflictException;
import com.dinisjovete.restwithspringbootjava.exception.email.EmailException;
import com.dinisjovete.restwithspringbootjava.exception.excel_csv.InvalidFileContentException;
import com.dinisjovete.restwithspringbootjava.exception.excel_csv.UnsupportedFileFormatException;
import com.dinisjovete.restwithspringbootjava.exception.project_exception.ResourceNotFoundException;
import com.dinisjovete.restwithspringbootjava.exception.upload.FileStorageException;
import com.dinisjovete.restwithspringbootjava.exception.upload.InvalidFileException;
import com.dinisjovete.restwithspringbootjava.exception.upload.StoredFileNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mapping.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/**
 * Centraliza o tratamento de exceções lançadas durante as requisições
 * dos controllers e retorna respostas HTTP padronizadas.
 *
 * O Spring identifica o método adequado por meio de {@code @ExceptionHandler}.
 *
 * Importante: como existe um handler genérico para {@link Exception}, toda exceção nova
 * precisa de um handler próprio aqui. O {@code @ResponseStatus} da classe da exceção não
 * é consultado quando um handler do advice já captura a exceção.
 *
 * FORMATO ÚNICO: toda resposta de erro da API usa {@link ExceptionResponse}.
 * Inclusive os erros que o próprio Spring trata (JSON mal formado, método HTTP
 * não suportado, arquivo acima do limite etc.), que por padrão sairiam no formato
 * ProblemDetail. Veja handleExceptionInternal().
 */
@RestControllerAdvice
public class CustomEntityResponseHandler_RealProject
        extends ResponseEntityExceptionHandler {

    private static final Logger logger =
            LoggerFactory.getLogger(CustomEntityResponseHandler_RealProject.class);

    // ---------------------------------------------------------------------
    // Recursos não encontrados (404)
    // ---------------------------------------------------------------------

    /**
     * Trata exceções lançadas quando um recurso solicitado não é encontrado.
     *
     * @return resposta HTTP 404 (NOT_FOUND)
     */
    @ExceptionHandler(ResourceNotFoundException.class)
    public final ResponseEntity<ExceptionResponse> handleNotFoundExceptions(
            ResourceNotFoundException exception,
            WebRequest request) {

        return buildResponse(exception, request, HttpStatus.NOT_FOUND);
    }

    /**
     * Trata o pedido de download de um arquivo que não existe no servidor.
     *
     * @return resposta HTTP 404 (NOT_FOUND)
     */
    @ExceptionHandler(StoredFileNotFoundException.class)
    public final ResponseEntity<ExceptionResponse> handleStoredFileNotFoundException(
            StoredFileNotFoundException exception,
            WebRequest request) {

        return buildResponse(exception, request, HttpStatus.NOT_FOUND);
    }

    // ---------------------------------------------------------------------
    // Requisições inválidas (400)
    // ---------------------------------------------------------------------

    /**
     * Trata erros de validação causados por argumentos inválidos, como falhas
     * nas validações de DTOs anotados com {@code @Valid}.
     *
     * Vale para as duas formas de entrada:
     *   - @RequestBody (JSON), como em POST /email/v1;
     *   - @ModelAttribute (form-data), como em POST /email/v1/attachment.
     *
     * Cada mensagem vem com o NOME DO CAMPO na frente, para o cliente saber
     * exatamente o que corrigir. Em listas, o índice indica o item:
     *   "to[1]: Informe um endereço de e-mail válido."  → o SEGUNDO e-mail está errado.
     *
     * As mensagens são ordenadas para que a resposta seja sempre igual
     * para a mesma entrada (o Bean Validation não garante ordem).
     *
     * Observação: o nome mostrado é o do campo Java. Nos DTOs de e-mail ele é
     * igual ao do JSON; em DTOs com @JsonProperty diferente (ex.: Person), o
     * nome Java aparece no lugar do nome do JSON.
     *
     * @return resposta HTTP 400 (BAD_REQUEST)
     */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {

        List<ObjectError> erros = ex.getBindingResult().getAllErrors();
        List<String> mensagens = new ArrayList<>();

        for (int i = 0; i < erros.size(); i++) {
            ObjectError erro = erros.get(i);

            // FieldError: erro ligado a um campo (ex.: subject, to[0]).
            // ObjectError puro: regra que vale para o objeto inteiro, sem campo.
            if (erro instanceof FieldError campo) {
                mensagens.add(campo.getField() + ": " + campo.getDefaultMessage());
            } else {
                mensagens.add(erro.getDefaultMessage());
            }
        }

        Collections.sort(mensagens);

        // Junta as mensagens separadas por "; " (o separador só aparece ENTRE elas).
        // Ex.: "subject: O assunto é obrigatório.; to[0]: Informe um endereço de e-mail válido."
        String errors = String.join("; ", mensagens);

        ExceptionResponse response = new ExceptionResponse(
                new Date(),
                errors,
                request.getDescription(false));

        return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
    }

    /**
     * Trata corpos de requisição que não podem ser lidos: JSON mal formado,
     * vírgula sobrando, ou tipo errado (ex.: "to": "a@x.com" quando a API
     * espera uma lista).
     *
     * A mensagem técnica do Jackson NÃO vai para o cliente: ela expõe nomes de
     * classes Java (ex.: java.util.ArrayList). O cliente recebe uma mensagem clara;
     * o detalhe fica no log em nível debug, para investigação.
     *
     * Por ser erro do cliente, não é registrado como erro no log.
     *
     * @return resposta HTTP 400 (BAD_REQUEST)
     */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {

        logger.debug("Corpo da requisição ilegível", ex);

        ExceptionResponse response = new ExceptionResponse(
                new Date(),
                "Corpo da requisição inválido. Verifique o formato do JSON e os tipos dos campos.",
                request.getDescription(false));

        return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
    }

    /**
     * Trata pedidos de ordenação que usam um campo inexistente na entidade,
     * como em {@code ?sort=campoInexistente}.
     *
     * @return resposta HTTP 400 (BAD_REQUEST)
     */
    @ExceptionHandler(PropertyReferenceException.class)
    public final ResponseEntity<ExceptionResponse> handleInvalidSortProperty(
            PropertyReferenceException exception,
            WebRequest request) {

        ExceptionResponse response = new ExceptionResponse(
                new Date(),
                "Campo de ordenação inválido: '" + exception.getPropertyName() + "'",
                request.getDescription(false));

        return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
    }

    /**
     * Trata arquivos enviados pelo cliente que são inválidos: vazios, com extensão
     * não permitida, com conteúdo diferente da extensão ou com caminho suspeito.
     *
     * @return resposta HTTP 400 (BAD_REQUEST)
     */
    @ExceptionHandler(InvalidFileException.class)
    public final ResponseEntity<ExceptionResponse> handleInvalidFileException(
            InvalidFileException exception,
            WebRequest request) {

        return buildResponse(exception, request, HttpStatus.BAD_REQUEST);
    }

    /**
     * Trata arquivos de importação (CSV ou XLSX) cujo CONTEÚDO é inválido:
     * arquivo vazio, colunas obrigatórias em falta, linha malformada ou valor
     * que não pode ser convertido (número, data ou perfil).
     *
     * A mensagem já informa a linha/registro e a coluna com problema, então é
     * devolvida ao cliente para que ele saiba exatamente o que corrigir.
     * Por ser um erro do arquivo enviado, e não do servidor, não é registrada
     * como erro no log.
     *
     * @return resposta HTTP 400 (BAD_REQUEST)
     */
    @ExceptionHandler(InvalidFileContentException.class)
    public final ResponseEntity<ExceptionResponse> handleInvalidFileContentException(
            InvalidFileContentException exception,
            WebRequest request) {

        return buildResponse(exception, request, HttpStatus.BAD_REQUEST);
    }

    /**
     * Trata tentativas de importar ou exportar arquivos com formato não suportado,
     * como extensões diferentes de CSV ou Excel.
     *
     * @return resposta HTTP 400 (BAD_REQUEST)
     */
    @ExceptionHandler(UnsupportedFileFormatException.class)
    public final ResponseEntity<ExceptionResponse> handleUnsupportedFileFormat(
            UnsupportedFileFormatException exception,
            WebRequest request) {

        return buildResponse(exception, request, HttpStatus.BAD_REQUEST);
    }

    // ---------------------------------------------------------------------
    // Conflitos (409)
    // ---------------------------------------------------------------------

    /**
     * Trata tentativas de cadastrar um recurso que já existe, como e-mail ou CPF
     * duplicado. É um erro do cliente (dado em conflito), não do servidor, por isso
     * não é registrado como erro no log.
     *
     * @return resposta HTTP 409 (CONFLICT)
     */
    @ExceptionHandler(ResourceConflictException.class)
    public final ResponseEntity<ExceptionResponse> handleResourceConflictException(
            ResourceConflictException exception,
            WebRequest request) {

        return buildResponse(exception, request, HttpStatus.CONFLICT);
    }

    // ---------------------------------------------------------------------
    // Arquivo grande demais (413)
    // ---------------------------------------------------------------------

    /**
     * Trata uploads acima do limite configurado em
     * spring.servlet.multipart.max-file-size / max-request-size.
     *
     * O Spring lança a exceção antes de chegar ao controller, por isso ela é
     * tratada aqui e não no service. Erro do cliente: não vai para o log como erro.
     *
     * @return resposta HTTP 413 (PAYLOAD_TOO_LARGE)
     */
    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {

        ExceptionResponse response = new ExceptionResponse(
                new Date(),
                "O arquivo enviado excede o tamanho máximo permitido.",
                request.getDescription(false));

        return new ResponseEntity<>(response, HttpStatus.PAYLOAD_TOO_LARGE);
    }

    // ---------------------------------------------------------------------
    // Serviço externo indisponível (503)
    // ---------------------------------------------------------------------

    /**
     * Trata falhas no envio de e-mails, como erro de autenticação,
     * servidor SMTP indisponível ou problema de comunicação.
     *
     * 503 (e não 500): a falha não é um defeito da aplicação, e sim de um
     * serviço do qual ela depende (o servidor de e-mail). O 503 indica ao
     * cliente que a operação pode funcionar se for tentada mais tarde.
     *
     * Dados inválidos NÃO chegam aqui: são barrados antes, pelo @Valid (400).
     *
     * A causa técnica é registrada no log; o cliente recebe apenas a
     * mensagem definida na {@link EmailException}.
     *
     * @return resposta HTTP 503 (SERVICE_UNAVAILABLE)
     */
    @ExceptionHandler(EmailException.class)
    public final ResponseEntity<ExceptionResponse> handleEmailException(
            EmailException exception,
            WebRequest request) {

        logger.error("Falha ao enviar e-mail", exception);

        return buildResponse(exception, request, HttpStatus.SERVICE_UNAVAILABLE);
    }

    // ---------------------------------------------------------------------
    // Falhas do servidor (500)
    // ---------------------------------------------------------------------

    /**
     * Trata falhas inesperadas ao salvar ou recuperar arquivos.
     *
     * @return resposta HTTP 500 (INTERNAL_SERVER_ERROR)
     */
    @ExceptionHandler(FileStorageException.class)
    public final ResponseEntity<ExceptionResponse> handleFileStorageException(
            FileStorageException exception,
            WebRequest request) {

        // Registra a causa técnica (ex.: IOException) no log; o cliente recebe só a mensagem.
        logger.error("Falha ao armazenar ou recuperar arquivo", exception);

        return buildResponse(exception, request, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    /**
     * Trata exceções sem um tratamento específico nesta classe.
     * Deve ser o último handler da classe, como rede de segurança.
     *
     * SEGURANÇA: a mensagem da exceção NÃO é devolvida ao cliente. Num erro
     * inesperado ela pode conter SQL, nomes de tabelas, caminhos de arquivos
     * ou detalhes internos de bibliotecas. O cliente recebe uma mensagem
     * genérica; o detalhe completo fica no log.
     *
     * @return resposta HTTP 500 (INTERNAL_SERVER_ERROR)
     */
    @ExceptionHandler(Exception.class)
    public final ResponseEntity<ExceptionResponse> handleAllException(
            Exception exception,
            WebRequest request) {

        // Sem este log, erros inesperados seriam devolvidos ao cliente sem deixar rastro no servidor.
        logger.error("Erro inesperado ao processar a requisição", exception);

        ExceptionResponse response = new ExceptionResponse(
                new Date(),
                "Erro interno no servidor. Tente novamente mais tarde.",
                request.getDescription(false));

        return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    // ---------------------------------------------------------------------
    // Padronização das respostas tratadas pelo próprio Spring
    // ---------------------------------------------------------------------

    /**
     * Ponto por onde passam TODAS as respostas que o ResponseEntityExceptionHandler
     * monta sozinho e que não sobrescrevemos acima, como:
     *   - 405: método HTTP não suportado (ex.: GET em rota só POST);
     *   - 415: Content-Type não suportado (ex.: JSON na rota de form-data);
     *   - 400: parte do multipart ou parâmetro obrigatório ausente.
     *
     * Por padrão, essas respostas saem no formato ProblemDetail. Aqui chamamos o
     * comportamento original (super) e só trocamos o CORPO por ExceptionResponse,
     * mantendo o status e os cabeçalhos que o Spring definiu (ex.: o cabeçalho
     * Allow no 405). Assim a API inteira responde erros no mesmo formato.
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex,
            Object body,
            HttpHeaders headers,
            HttpStatusCode statusCode,
            WebRequest request) {

        ResponseEntity<Object> padrao =
                super.handleExceptionInternal(ex, body, headers, statusCode, request);

        // O Spring devolve null quando a resposta já foi enviada ao cliente;
        // nesse caso não há mais nada a fazer.
        if (padrao == null) {
            return null;
        }

        // Reaproveita a descrição que o Spring montou no ProblemDetail.
        String mensagem = "Requisição inválida.";
        if (padrao.getBody() instanceof ProblemDetail detalhe && detalhe.getDetail() != null) {
            mensagem = detalhe.getDetail();
        }

        ExceptionResponse response = new ExceptionResponse(
                new Date(),
                mensagem,
                request.getDescription(false));

        return new ResponseEntity<>(response, padrao.getHeaders(), padrao.getStatusCode());
    }

    // ---------------------------------------------------------------------
    // Método auxiliar
    // ---------------------------------------------------------------------

    /** Monta a resposta padronizada (data, mensagem e detalhes da requisição) com o status informado. */
    private ResponseEntity<ExceptionResponse> buildResponse(
            Exception exception,
            WebRequest request,
            HttpStatus status) {

        ExceptionResponse response = new ExceptionResponse(
                new Date(),
                exception.getMessage(),
                request.getDescription(false));

        return new ResponseEntity<>(response, status);
    }

    // ---------------------------------------------------------------------
    // Não autenticado (401) e sem permissão (403)
    // ---------------------------------------------------------------------

    /**
     * Trata falhas de autenticação no login: senha errada, login inexistente,
     * conta bloqueada, desabilitada ou expirada (todas filhas de
     * AuthenticationException).
     *
     * A mensagem é genérica de propósito: não revela se o login existe nem o
     * estado da conta (evita descobrir quais logins são válidos). O tipo exato
     * da falha fica só no log, em nível debug.
     *
     * @return resposta HTTP 401 (UNAUTHORIZED)
     */
    @ExceptionHandler(AuthenticationException.class)
    public final ResponseEntity<ExceptionResponse> handleAuthenticationException(
            AuthenticationException exception,
            WebRequest request) {

        logger.debug("Falha de autenticação: {}", exception.getClass().getSimpleName());

        ExceptionResponse response = new ExceptionResponse(
                new Date(),
                "Login ou senha inválidos.",
                request.getDescription(false));

        return new ResponseEntity<>(response, HttpStatus.UNAUTHORIZED);
    }

    /**
     * Trata o usuário autenticado que tenta algo para o qual não tem permissão
     * (será usado quando entrar o @PreAuthorize nos controllers).
     *
     * Sem este handler, o handler genérico de Exception transformaria o 403 em 500.
     *
     * @return resposta HTTP 403 (FORBIDDEN)
     */
    @ExceptionHandler(AccessDeniedException.class)
    public final ResponseEntity<ExceptionResponse> handleAccessDeniedException(
            AccessDeniedException exception,
            WebRequest request) {

        ExceptionResponse response = new ExceptionResponse(
                new Date(),
                "Acesso negado. Você não tem permissão para esta operação.",
                request.getDescription(false));

        return new ResponseEntity<>(response, HttpStatus.FORBIDDEN);
    }
}