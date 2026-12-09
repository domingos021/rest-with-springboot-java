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
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Date;
import org.springframework.validation.ObjectError;
import java.util.stream.Collectors;

/**
 * Centraliza o tratamento de exceções lançadas durante as requisições
 * dos controllers e retorna respostas HTTP padronizadas.
 *
 * O Spring identifica o método adequado por meio de {@code @ExceptionHandler}.
 *
 * Importante: como existe um handler genérico para {@link Exception}, toda exceção nova
 * precisa de um handler próprio aqui. O {@code @ResponseStatus} da classe da exceção não
 * é consultado quando um handler do advice já captura a exceção.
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
     * As mensagens de validação são reunidas em uma única resposta HTTP 400
     * (BAD_REQUEST).
     */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {

        // Junta as mensagens de todos os erros de validação em um único texto,
        // separadas por "; " (o separador só aparece ENTRE as mensagens, nunca no final).
        // Ex.: "O destinatário é obrigatório.; O assunto deve ter no máximo 200 caracteres."
        String errors = ex.getBindingResult().getAllErrors().stream()
                .map(ObjectError::getDefaultMessage)
                .collect(Collectors.joining("; "));

        ExceptionResponse response = new ExceptionResponse(
                new Date(),
                errors,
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
     * @return resposta HTTP 500 (INTERNAL_SERVER_ERROR)
     */
    @ExceptionHandler(Exception.class)
    public final ResponseEntity<ExceptionResponse> handleAllException(
            Exception exception,
            WebRequest request) {

        // Sem este log, erros inesperados seriam devolvidos ao cliente sem deixar rastro no servidor.
        logger.error("Erro inesperado ao processar a requisição", exception);

        return buildResponse(exception, request, HttpStatus.INTERNAL_SERVER_ERROR);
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


    /**
     * Trata falhas no envio de e-mails, como erro de autenticação,
     * servidor SMTP indisponível ou problema ao montar a mensagem.
     *
     * A causa técnica é registrada no log; o cliente recebe apenas a
     * mensagem definida na {@link EmailException}.
     *
     * @return resposta HTTP 500 (INTERNAL_SERVER_ERROR)
     */
    @ExceptionHandler(EmailException.class)
    public final ResponseEntity<ExceptionResponse> handleEmailException(
            EmailException exception,
            WebRequest request) {

        logger.error("Falha ao enviar e-mail", exception);

        return buildResponse(exception, request, HttpStatus.INTERNAL_SERVER_ERROR);
    }
}