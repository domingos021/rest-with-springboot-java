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

        /*
         * O (authenticate) e o método da interface  authenticationManager que  valida o e-mail e a senha recebidos.
         * Para isso, recebe um UsernamePasswordAuthenticationToken com essas credenciais.
         * Se forem válidas, retorna um objeto Authentication autenticado.
         * Esse objeto contém o principal, que representa o usuário autenticado.
         * O resultado da autenticação é guardado na variável authentication.
         */
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        dto.getEmail(),
                        dto.getPassword()
                )
        );

        /*
         * Obtém o principal do Authentication.
         * Neste projeto, o principal é o UserDetails do usuário autenticado.
         */
        /*
         * O principal é o próprio usuário que está tentando fazer login e foi autenticado.
         * Neste fluxo, ele é representado pelo UserDetails que o Spring encontra usando
         * o e-mail informado.
         *
         * O UsernamePasswordAuthenticationToken criado com o e-mail e a senha é apenas
         * a solicitação de autenticação. Depois que o AuthenticationManager valida as
         * credenciais, authentication.getPrincipal() retorna a representação do usuário
         * autenticado. No código, esse principal é guardado na variável user.
         */
        UserDetails user = (UserDetails) authentication.getPrincipal();


        List<String> roles = user.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();

        return tokenProvider.createAccessToken(user.getUsername(), roles);
    }
}