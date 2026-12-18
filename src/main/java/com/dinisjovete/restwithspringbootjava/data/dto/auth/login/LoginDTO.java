package com.dinisjovete.restwithspringbootjava.data.dto.auth.login;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import jakarta.validation.constraints.NotBlank;

import java.io.Serial;
import java.io.Serializable;

/*
 * Contrato de ENTRADA do login (POST /auth/signin).
 * Sem toString(): a senha chega em texto puro e não pode vazar em log.
 */
@JsonPropertyOrder({"Email", "Senha"})
public class LoginDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    // NOVO: o e-mail é o login. Só @NotBlank (sem @Email) de propósito: no login não se
    // valida o formato, só se confere as credenciais; assim contas antigas, cujo login
    // ainda não é um e-mail, continuam entrando. O AuthService normaliza o valor.
    @JsonProperty("Email")
    @NotBlank(message = "O e-mail é obrigatório.")
    private String email;

    @JsonProperty("Senha")
    @NotBlank(message = "A senha é obrigatória.")
    private String password;

    public LoginDTO() {
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}