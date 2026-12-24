package com.dinisjovete.restwithspringbootjava.integration_tests.config;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import com.dinisjovete.restwithspringbootjava.data_model.entities.auth.PermissionType;
import com.dinisjovete.restwithspringbootjava.security.jwt.JwtTokenProvider;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;


/*
 * Configuração moderna: o @ServiceConnection faz o Spring Boot
 * configurar sozinho URL, usuário, senha e driver.
 *
 * Fluxo:
 * static { start() } -> Container PostgreSQL sobe (uma vez por JVM)
 *      -> @ServiceConnection -> Spring Boot + Flyway + JPA
 */
public abstract class AbstractIntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16");

    static {
        postgres.start();
    }

    @Autowired
    private JwtTokenProvider tokenProvider;

    // Gera um token de teste, sem login e sem senha no código.
    protected String bearerToken() {
        return "Bearer " + tokenProvider
                .createAccessToken("leandro", List.of(PermissionType.ADMIN.name()))
                .getAccessToken();
    }
}