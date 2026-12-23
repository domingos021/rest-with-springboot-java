package com.dinisjovete.restwithspringbootjava.services.auth.token;

import com.dinisjovete.restwithspringbootjava.data_model.entities.auth.RefreshToken;
import com.dinisjovete.restwithspringbootjava.data_model.entities.auth.User;
import com.dinisjovete.restwithspringbootjava.repositories.auth.token.RefreshTokenRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AccountStatusUserDetailsChecker;
import org.springframework.security.authentication.BadCredentialsException;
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
 * Cria, valida e troca os refresh tokens.
 * O refresh token serve para obter novos tokens sem o usuário digitar a senha de novo.
 * É um valor aleatório (não é um JWT), e o banco guarda somente o hash dele:
 * se o banco vazar, os tokens originais não ficam expostos.
 * "Família" é o conjunto de tokens que nasceram do mesmo login.
 */
@Service
public class RefreshTokenService {

    private final RefreshTokenRepository repository;
    private final long validityInMilliseconds; // validade do refresh token, em milissegundos.
    private final SecureRandom secureRandom = new SecureRandom(); // gerador aleatório seguro.

    // O Spring injeta o repositório e lê a validade das propriedades da aplicação.
    public RefreshTokenService(
            RefreshTokenRepository repository,
            @Value("${security.jwt.refresh-expire-length}") long validityInMilliseconds) {
        this.repository = repository;
        this.validityInMilliseconds = validityInMilliseconds;
    }

    // Resultado do login ou da troca: dono do token, token original e expiração.
    public record Issued(User user, String refreshToken, Instant expiresAt) {
    }

    /*
     * Usado no login: cria uma família nova, salva o hash e devolve o token original.
     * O token original não é armazenado: depois de entregue ao cliente,
     * o servidor não consegue recuperá-lo.
     */
    @Transactional
    public Issued create(User user) {
        return issue(user, UUID.randomUUID(), Instant.now());
    }

    /*
     * Usado na renovação (cada token só pode ser usado uma vez):
     * 1. Busca o token pelo hash; se não existir, recusa.
     * 2. Se já estava revogado, revoga a família inteira e recusa.
     * 3. Se expirou, recusa.
     * 4. Se a conta estiver bloqueada, desabilitada ou expirada, recusa.
     * 5. Revoga o token atual e cria outro na MESMA família.
     *
     * noRollbackFor: por padrão, a exceção desfaria a transação,
     * inclusive a revogação da família feita no passo 2.
     */
    @Transactional(noRollbackFor = BadCredentialsException.class)
    public Issued rotate(String token) {
        Instant now = Instant.now();

        // A busca é pelo hash, porque o token original não existe no banco.
        RefreshToken current = repository.findByTokenHash(hash(token))
                .orElseThrow(() -> new BadCredentialsException("Refresh token inválido!"));

        // Token já revogado sendo usado de novo: possível roubo, derruba a família.
        if (current.getRevokedAt() != null) {
            repository.revokeFamily(current.getFamilyId(), now);
            throw new BadCredentialsException("Refresh token inválido!");
        }

        // Expirado: só vale se a expiração ainda estiver no futuro.
        // A mensagem é a mesma nos três casos para não revelar o motivo da recusa.
        if (!current.getExpiresAt().isAfter(now)) {
            throw new BadCredentialsException("Refresh token inválido!");
        }

        // Conta bloqueada ou desabilitada não renova. Também carrega o usuário (LAZY).
        User user = current.getUser();
        new AccountStatusUserDetailsChecker().check(user);

        current.setRevokedAt(now); // o Hibernate grava no fim da transação.

        return issue(user, current.getFamilyId(), now);
    }

    // Usado no logout: revoga a família inteira. Se o token não existir, não faz nada.
    @Transactional
    public void revoke(String token) {
        repository.findByTokenHash(hash(token))
                .ifPresent(current ->
                        repository.revokeFamily(current.getFamilyId(), Instant.now()));
    }

    // Usado por create() e rotate(): gera o token, calcula a expiração,
    // salva o hash na família informada e devolve o token original.
    private Issued issue(User user, UUID familyId, Instant now) {
        String token = generateToken();
        Instant expiresAt = now.plusMillis(validityInMilliseconds);

        repository.save(new RefreshToken(user, hash(token), familyId, expiresAt));

        return new Issued(user, token, expiresAt);
    }

    // Métodos auxiliares
    // 32 bytes aleatórios (256 bits), praticamente impossíveis de adivinhar.
    // Base64 próprio para URL e sem "=" no final, resultando em 43 caracteres.
    private String generateToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /*
     * SHA-256 em hexadecimal (64 caracteres). Não usamos BCrypt porque ele gera um
     * resultado diferente a cada vez, e precisamos do mesmo hash para buscar no banco.
     * SHA-256 é suficiente aqui porque o token é longo e aleatório, ao contrário de uma senha.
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