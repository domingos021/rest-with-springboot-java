package com.dinisjovete.restwithspringbootjava.config.upload;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * Propriedades de upload de arquivos, lidas do {@code application.yml} / {@code application.properties}
 * com o prefixo {@code file}.
 *
 * <p>Exemplo ({@code application.yml}):</p>
 * <pre>
 * file:
 *   upload-dir: ./uploads
 * </pre>
 *
 * <p>A anotação {@link Validated} faz com que a aplicação falhe ao iniciar se a propriedade
 * {@code file.upload-dir} estiver ausente ou em branco, em vez de quebrar mais tarde com
 * um {@code NullPointerException} no {@code FileStorageService}.</p>
 */
@Component
@Validated
@ConfigurationProperties(prefix = "file")
public class FileStorageConfig {

    /** Diretório onde os arquivos enviados são salvos (propriedade {@code file.upload-dir}). */
    @NotBlank(message = "A propriedade 'file.upload-dir' é obrigatória.")
    private String uploadDir;

    public String getUploadDir() {
        return uploadDir;
    }

    public void setUploadDir(String uploadDir) {
        this.uploadDir = uploadDir;
    }
}