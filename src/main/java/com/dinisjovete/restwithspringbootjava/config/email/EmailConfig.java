package com.dinisjovete.restwithspringbootjava.config.email;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Classe de configuração de e-mail.
 * Carrega as propriedades com o prefixo "email" definidas no arquivo
 * application.properties para que a aplicação possa acessá-las.
 * ================================================================
 * Disponibiliza para a aplicação as configurações de e-mail definidas
 * no arquivo application.properties.
 */

@Configuration
@ConfigurationProperties(prefix = "email")
public class EmailConfig {

    private String host; // email.host
    private Integer port; // email.port
    private String username; // email.username
    private String password; // email.password
    private String subject; // email.subject
    private String message; // email.message

    public EmailConfig() {}

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public Integer getPort() {
        return port;
    }

    public void setPort(Integer port) {
        this.port = port;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}