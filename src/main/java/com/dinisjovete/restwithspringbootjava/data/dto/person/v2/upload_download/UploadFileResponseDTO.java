package com.dinisjovete.restwithspringbootjava.data.dto.person.v2.upload_download;

import java.io.Serial;
import java.io.Serializable;
import java.util.Objects;

/**
 * Resposta devolvida ao cliente depois de um upload bem-sucedido.
 */
public class UploadFileResponseDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** Nome com que o arquivo foi salvo no servidor. */
    private String fileName;

    /** URL a partir da qual o arquivo pode ser baixado. */
    private String fileDownloadUri;

    /** Tipo MIME informado pelo cliente (ex.: {@code application/pdf}). */
    private String contentType;

    /** Tamanho do arquivo em bytes. */
    private long size;

    // ---------------------------------------------------------------------
    // Construtores
    // ---------------------------------------------------------------------

    /** Construtor vazio, necessário para a desserialização (ex.: Jackson). */
    public UploadFileResponseDTO() {
    }

    public UploadFileResponseDTO(String fileName, String fileDownloadUri, String contentType, long size) {
        this.fileName = fileName;
        this.fileDownloadUri = fileDownloadUri;
        this.contentType = contentType;
        this.size = size;
    }

    // ---------------------------------------------------------------------
    // Getters e setters
    // ---------------------------------------------------------------------

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getFileDownloadUri() {
        return fileDownloadUri;
    }

    public void setFileDownloadUri(String fileDownloadUri) {
        this.fileDownloadUri = fileDownloadUri;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public long getSize() {
        return size;
    }

    public void setSize(long size) {
        this.size = size;
    }

    // ---------------------------------------------------------------------
    // equals, hashCode e toString (usam todos os campos)
    // ---------------------------------------------------------------------

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof UploadFileResponseDTO that)) return false;
        return size == that.size
                && Objects.equals(fileName, that.fileName)
                && Objects.equals(fileDownloadUri, that.fileDownloadUri)
                && Objects.equals(contentType, that.contentType);
    }

    @Override
    public int hashCode() {
        return Objects.hash(fileName, fileDownloadUri, contentType, size);
    }

    @Override
    public String toString() {
        return "UploadFileResponseDTO{" +
                "fileName='" + fileName + '\'' +
                ", fileDownloadUri='" + fileDownloadUri + '\'' +
                ", contentType='" + contentType + '\'' +
                ", size=" + size +
                '}';
    }
}