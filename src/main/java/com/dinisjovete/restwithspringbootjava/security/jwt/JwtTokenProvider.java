package com.dinisjovete.restwithspringbootjava.security.jwt;

import com.dinisjovete.restwithspringbootjava.data.dto.auth.login.TokenDTO;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AccountStatusUserDetailsChecker;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;

/*
 * Cria, valida e lê tokens JWT (assinados com HS256).
 */
@Component
public class JwtTokenProvider {

    private static final Logger logger = LoggerFactory.getLogger(JwtTokenProvider.class);

    private static final String BEARER_PREFIX = "Bearer ";

    private final SecretKey key;
    private final long validityInMilliseconds;
    private final UserDetailsService userDetailsService;

    public JwtTokenProvider(
            @Value("${security.jwt.secret}") String secret,
            @Value("${security.jwt.expire-length}") long validityInMilliseconds,
            UserDetailsService userDetailsService
    ) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.validityInMilliseconds = validityInMilliseconds;
        this.userDetailsService = userDetailsService;
    }

    // Gera o token de acesso: login no "subject", perfis em "roles".
    public TokenDTO createAccessToken(String userName, List<String> roles) {
        Instant now = Instant.now();
        Instant expiration = now.plusMillis(validityInMilliseconds);

        String token = Jwts.builder()
                .subject(userName)
                .claim("roles", roles)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiration))
                .signWith(key)
                .compact();

        return new TokenDTO(userName, true, now, expiration, token);
    }

    // Extrai o token do cabeçalho "Authorization: Bearer <token>" (ou null).
    public String resolveToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            return header.substring(BEARER_PREFIX.length()).trim();
        }
        return null;
    }

    // Token com assinatura falsa, adulterado ou expirado devolve false.
    public boolean validateToken(String token) {
        try {
            parseClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            logger.debug("Invalid JWT: {}", e.getMessage());
            return false;
        }
    }

    /*
     * Recarrega o usuário no banco a cada requisição. Assim, uma conta
     * bloqueada, desabilitada ou apagada perde o acesso na hora, mesmo com
     * um token ainda dentro da validade.
     */
    public Authentication getAuthentication(String token) {
        String userName = parseClaims(token).getSubject();
        UserDetails user = userDetailsService.loadUserByUsername(userName);

        // Lança DisabledException, LockedException etc. se a conta não estiver liberada.
        new AccountStatusUserDetailsChecker().check(user);

        return new UsernamePasswordAuthenticationToken(user, "", user.getAuthorities());
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
