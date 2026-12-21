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

    private final SecretKey key; // chave secreta usada para assinar e verificar o JWT.
    private final long validityInMilliseconds; // duração de validade do token, em milissegundos.
    private final UserDetailsService userDetailsService;  // serviço que procura os dados do usuário pelo nome de usuário.

    public JwtTokenProvider(
            /*
             * O Spring resolve os valores e dependências usados pelo construtor:
             *
             * - @Value("${security.jwt.secret}") lê a propriedade security.jwt.secret
             *   da configuração da aplicação e a coloca em secret.
             * - @Value("${security.jwt.expire-length}") lê a propriedade
             *   security.jwt.expire-length e a coloca em validityInMilliseconds.
             *   Esse valor define por quantos milissegundos o token será válido.
             * - UserDetailsService é um serviço gerenciado pelo Spring, recebido por
             *   injeção de dependência. Ele será usado para carregar os dados do usuário.
             */
            @Value("${security.jwt.secret}") String secret,
            @Value("${security.jwt.expire-length}") long validityInMilliseconds,
            UserDetailsService userDetailsService
    ) {
        /*
        * Converte o segredo em bytes(sequence numerica usando UTF-8 e cria uma chave HMAC para o JWT.
        * Ex: "abc" para  [97, 98, 99]
        *  Essa chave é usada tanto para assinar o token quanto para verificar depois se a assinatura continua correta.
         */
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.validityInMilliseconds = validityInMilliseconds;
        this.userDetailsService = userDetailsService;
    }

    // Criar o token de acesso

    // Gera o token de acesso: login no "subject", perfis em "roles".
    public TokenDTO createAccessToken(String userName, List<String> roles) {
        Instant now = Instant.now();
        /*
         now.plusMillis
         * Soma ao horário atual (now) o tempo de validade configurado em
         * validityInMilliseconds, que está em milissegundos.
         * O resultado é a data e hora em que o token expira.
         */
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
                .verifyWith(key)          // Configura a chave usada para verificar a assinatura.
                .build()                  // Cria o parser com essa configuração.
                .parseSignedClaims(token) // Analisa o JWT assinado e verifica sua assinatura.
                .getPayload();            // Retorna as claims, como subject e datas de validade.
    }
}
