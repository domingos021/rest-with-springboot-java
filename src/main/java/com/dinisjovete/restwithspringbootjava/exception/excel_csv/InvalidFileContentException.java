package com.dinisjovete.restwithspringbootjava.exception.excel_csv;

/**
 * Lançada quando o CONTEÚDO de um arquivo de importação (CSV ou XLSX) é inválido:
 * arquivo vazio, colunas obrigatórias em falta, linha malformada ou valor que
 * não pode ser convertido (número, data ou perfil).
 *
 * A mensagem já informa a linha/registro e a coluna com problema, para que o
 * cliente saiba exatamente o que corrigir. Tratada em
 * {@code CustomEntityResponseHandler_RealProject} como HTTP 400.
 *
 * Diferença para {@link UnsupportedFileFormatException}: aquela rejeita a
 * EXTENSÃO/formato do arquivo; esta rejeita o CONTEÚDO de um arquivo cujo
 * formato é aceito.
 */
public class InvalidFileContentException extends RuntimeException {

    public InvalidFileContentException(String message) {
        super(message);
    }

    public InvalidFileContentException(String message, Throwable cause) {
        super(message, cause);
    }
}