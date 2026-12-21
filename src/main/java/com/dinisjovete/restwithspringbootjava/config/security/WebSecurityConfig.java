package com.dinisjovete.restwithspringbootjava.config.security;

import com.dinisjovete.restwithspringbootjava.data_model.entities.auth.PermissionType;
import com.dinisjovete.restwithspringbootjava.security.jwt.JwtTokenFilter;
import com.dinisjovete.restwithspringbootjava.security.jwt.JwtTokenProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity // habilita @PreAuthorize nos controllers (regras por perfil, mais adiante)
public class WebSecurityConfig {

    private final JwtTokenProvider tokenProvider;

    public WebSecurityConfig(JwtTokenProvider tokenProvider) {
        this.tokenProvider = tokenProvider;
    }

    // Usa o UserDetailsService (UserService) e o PasswordEncoder que já existem como beans.
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration)
            throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                // CSRF protege sessões em cookie; com JWT no cabeçalho e sem sessão, não se aplica.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Sem credencial válida em rota protegida: 401 (o padrão seria 403).
                .exceptionHandling(handling ->
                        handling.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/auth/signin").permitAll()
                        .requestMatchers(HttpMethod.POST, "/user/v1").permitAll() // cadastro
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()

                        /*
                         * "MEUS DADOS": rota do próprio usuário logado.
                         *
                         * Qualquer usuário autenticado (COMMON_USER, MANAGER ou ADMIN) pode usar
                         * /user/v1/me, sem exigir uma permissão específica. Quem garante que ele
                         * só mexe nos PRÓPRIOS dados é o service: o usuário é identificado pelo
                         * token e nenhum id enviado pelo cliente é usado.
                         *
                         * Esta regra precisa ficar ACIMA das regras de /user/v1/** logo abaixo.
                         * O Spring usa a primeira regra que combina, e, se a de ADMIN viesse
                         * antes, ela capturaria o /me e um COMMON_USER receberia 403.
                         */
                        .requestMatchers("/user/v1/me").authenticated()

                        /*
                         * REGRAS POR PERMISSÃO (quem pode acessar o quê).
                         *
                         * Cada permissão vem da tabela user_permission, ligada ao usuário.
                         * O Spring Security a lê pelo getAuthority() da entidade Permission,
                         * que devolve o texto de description (ex.: "ADMIN"). Por isso usamos
                         * hasAuthority(...) e NÃO hasRole(...): hasRole procuraria "ROLE_ADMIN"
                         * e negaria o acesso mesmo com a permissão certa.
                         *
                         * PermissionType.X.name() devolve o mesmo texto gravado em description,
                         * sem escrever "ADMIN" na mão. Um erro de digitação vira erro de
                         * compilação, e não um acesso negado só em tempo de execução.
                         *
                         * A ORDEM IMPORTA: o Spring usa a primeira regra que combina com a
                         * requisição. Por isso as regras específicas ficam acima das gerais, e
                         * o POST /user/v1 (cadastro público) e o /user/v1/me continuam acima
                         * delas.
                         *
                         * Usuário logado sem a permissão exigida recebe 403 (Forbidden).
                         * Sem login ou com token inválido, recebe 401 (entry point acima).
                         *
                         * ATENÇÃO: as duas regras abaixo são um MODELO. Ajuste os caminhos e as
                         * permissões conforme os seus controllers. Do jeito que estão, apenas
                         * ADMIN altera usuários pelo /user/v1/{id}; o próprio usuário altera
                         * os seus dados pelo /user/v1/me, liberado acima.
                         */
                        .requestMatchers(HttpMethod.GET, "/user/v1/**")
                        .hasAnyAuthority(PermissionType.ADMIN.name(), PermissionType.MANAGER.name())
                        .requestMatchers("/user/v1/**")
                        .hasAuthority(PermissionType.ADMIN.name())

                        .anyRequest().authenticated()
                )
                .addFilterBefore(new JwtTokenFilter(tokenProvider), UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}