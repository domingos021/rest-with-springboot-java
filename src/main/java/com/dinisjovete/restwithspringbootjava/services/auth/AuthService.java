package com.dinisjovete.restwithspringbootjava.services.auth;

import com.dinisjovete.restwithspringbootjava.data.dto.auth.login.LoginDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.login.TokenDTO;
import com.dinisjovete.restwithspringbootjava.security.jwt.JwtTokenProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AuthService {

    private static final Logger logger = LoggerFactory.getLogger(AuthService.class);

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider tokenProvider;

    public AuthService(AuthenticationManager authenticationManager,
                       JwtTokenProvider tokenProvider) {
        this.authenticationManager = authenticationManager;
        this.tokenProvider = tokenProvider;
    }

    /*
     * O AuthenticationManager busca o usuário (UserDetailsServiceImpl), compara a senha
     * com o hash e confere o status da conta. Se algo falhar, lança uma
     * AuthenticationException (tratada como 401 no ControllerAdvice).
     *
     * NOVO: o e-mail digitado vai cru para o AuthenticationManager. Quem normaliza
     * (trim e minúsculas) é o UserDetailsServiceImpl, que ele chama por dentro.
     * O token usa user.getUsername(), ou seja, o e-mail como está salvo no banco.
     */
    public TokenDTO signIn(LoginDTO dto) {
        logger.info("Signing in a User!");

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(dto.getEmail(), dto.getPassword())
        );

        UserDetails user = (UserDetails) authentication.getPrincipal();

        List<String> roles = user.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();

        return tokenProvider.createAccessToken(user.getUsername(), roles);
    }
}