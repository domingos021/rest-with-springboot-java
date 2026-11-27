package com.dinisjovete.restwithspringbootjava.exception.upload;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Indica que o arquivo enviado (ou o nome solicitado) é inválido: vazio, extensão não permitida,
 * conteúdo diferente da extensão ou caminho inválido.
 *
 * <p>É um erro do cliente e resulta em resposta HTTP 400 (Bad Request). Falhas internas ao
 * salvar ou ler no disco continuam em {@link FileStorageException} (HTTP 500).</p>
 */
@ResponseStatus(HttpStatus.BAD_REQUEST)
public class InvalidFileException extends RuntimeException {

    public InvalidFileException(String message) {
        super(message);
    }
}