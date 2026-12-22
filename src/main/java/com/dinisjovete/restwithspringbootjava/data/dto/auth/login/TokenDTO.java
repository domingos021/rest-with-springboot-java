package com.dinisjovete.restwithspringbootjava.data.dto.auth.login;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/*
 * Contrato de RESPOSTA do login: o token que o cliente envia nas próximas
 * requisições (Authorization: Bearer <token>).
 * Traz também o refresh token, usado somente para renovar o access token.
 */
@JsonPropertyOrder({"Email", "Autenticado", "Criado_em", "Expira_em", "Token_de_acesso",
        "Refresh_token", "Refresh_expira_em"})
public class TokenDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    // NOVO: o e-mail do usuário autenticado (o login).
    @JsonProperty("Email")
    private String email;

    @JsonProperty("Autenticado")
    private boolean authenticated;

    @JsonProperty("Criado_em")
    private Instant created;

    @JsonProperty("Expira_em")
    private Instant expiration;

    @JsonProperty("Token_de_acesso")
    private String accessToken;

    // Refresh token: usado somente em POST /auth/refresh, nunca como Bearer.
    @JsonProperty("Refresh_token")
    private String refreshToken;

    @JsonProperty("Refresh_expira_em")
    private Instant refreshExpiration;

    public TokenDTO() {
    }

    // Os campos do refresh token são preenchidos depois, pelos setters.
    public TokenDTO(String email, boolean authenticated, Instant created,
                    Instant expiration, String accessToken) {
        this.email = email;
        this.authenticated = authenticated;
        this.created = created;
        this.expiration = expiration;
        this.accessToken = accessToken;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public boolean isAuthenticated() {
        return authenticated;
    }

    public void setAuthenticated(boolean authenticated) {
        this.authenticated = authenticated;
    }

    public Instant getCreated() {
        return created;
    }

    public void setCreated(Instant created) {
        this.created = created;
    }

    public Instant getExpiration() {
        return expiration;
    }

    public void setExpiration(Instant expiration) {
        this.expiration = expiration;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public void setAccessToken(String accessToken) {
        this.accessToken = accessToken;
    }

    public String getRefreshToken() {
        return refreshToken;
    }

    public void setRefreshToken(String refreshToken) {
        this.refreshToken = refreshToken;
    }

    public Instant getRefreshExpiration() {
        return refreshExpiration;
    }

    public void setRefreshExpiration(Instant refreshExpiration) {
        this.refreshExpiration = refreshExpiration;
    }
}