package com.dinisjovete.restwithspringbootjava.services.auth.token;

import com.dinisjovete.restwithspringbootjava.data_model.entities.auth.RefreshToken;
import com.dinisjovete.restwithspringbootjava.data_model.entities.auth.User;
import com.dinisjovete.restwithspringbootjava.repositories.auth.token.RefreshTokenRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/*
 * Cria os refresh tokens. O token é um valor aleatório (não é um JWT) e o banco
 * guarda somente o hash dele.
 */
@Service
public class RefreshTokenService {

    private final RefreshTokenRepository repository;
    private final long validityInMilliseconds; // validade do refresh token, em milissegundos.
    private final SecureRandom secureRandom = new SecureRandom(); // gerador aleatório seguro.

    public RefreshTokenService(
            RefreshTokenRepository repository,
            @Value("${security.jwt.refresh-expire-length}") long validityInMilliseconds) {
        this.repository = repository;
        this.validityInMilliseconds = validityInMilliseconds;
    }

    /*
     * Usado no login: cria uma família nova, salva o hash e devolve o token original.
     * Essa é a única vez em que o token original existe no servidor.
     */
    @Transactional
    public String create(User user) {
        String token = generateToken();

        RefreshToken refreshToken = new RefreshToken(
                user,
                hash(token),
                UUID.randomUUID(),
                Instant.now().plusMillis(validityInMilliseconds)
        );
        repository.save(refreshToken);

        return token;
    }

    // 32 bytes aleatórios, em Base64 próprio para URL e sem "=" no final.
    private String generateToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /*
     * SHA-256 em hexadecimal (64 caracteres). Não usamos BCrypt porque o hash
     * precisa ser sempre igual para o mesmo token, para permitir a busca no banco.
     */
    private String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] result = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(result);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }
}