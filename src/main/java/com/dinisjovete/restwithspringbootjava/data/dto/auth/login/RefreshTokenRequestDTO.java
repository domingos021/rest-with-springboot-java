package com.dinisjovete.restwithspringbootjava.data.dto.auth.login;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

import java.io.Serial;
import java.io.Serializable;

/*
 * Contrato de ENTRADA da renovação (POST /auth/refresh).
 * Sem toString(): o token não pode vazar em log.
 */
public class RefreshTokenRequestDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @JsonProperty("Refresh_token")
    @NotBlank(message = "O refresh token é obrigatório.")
    private String refreshToken;

    public RefreshTokenRequestDTO() {
    }

    public String getRefreshToken() {
        return refreshToken;
    }

    public void setRefreshToken(String refreshToken) {
        this.refreshToken = refreshToken;
    }
}