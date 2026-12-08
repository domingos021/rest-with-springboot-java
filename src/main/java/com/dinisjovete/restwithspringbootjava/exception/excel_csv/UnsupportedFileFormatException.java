package com.dinisjovete.restwithspringbootjava.exception.excel_csv;

public class UnsupportedFileFormatException extends RuntimeException {

    public UnsupportedFileFormatException(String fileName) {
        super("Formato de arquivo não suportado: " + fileName);
    }
}
