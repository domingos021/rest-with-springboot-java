package com.dinisjovete.restwithspringbootjava.config.security;

import com.dinisjovete.restwithspringbootjava.data_model.entities.auth.PermissionType;
import com.dinisjovete.restwithspringbootjava.security.jwt.JwtTokenFilter;
import com.dinisjovete.restwithspringbootjava.security.jwt.JwtTokenProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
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
                .httpBasic(AbstractHttpConfigurer::disable) // Desativa a autenticação HTTP Basic (usuário e senha no cabeçalho).
                .formLogin(AbstractHttpConfigurer::disable)  // Desativa a página de login padrão do Spring Security.

                // CSRF protege sessões em cookie; com JWT no cabeçalho e sem sessão, não se aplica.
                .csrf(AbstractHttpConfigurer::disable)

                // Usa a configuração de CORS do projeto e libera o preflight (OPTIONS) antes da autenticação.
                .cors(Customizer.withDefaults())

                // Não cria sessão HTTP: cada requisição deve trazer seu próprio JWT para ser autenticada.
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Sem credencial válida em rota protegida: 401 (o padrão seria 403).
                .exceptionHandling(handling ->
                        handling.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))

                /*
                 * AUTORIZAÇÕES: define quem pode acessar cada rota.
                 * Vale a primeira regra que combinar, por isso as
                 * específicas ficam acima das gerais.
                 *
                 * Específica: um endereço exato.
                 *     Ex.: /user/v1/me      -> apenas essa rota
                 *
                 * Geral: usa ** para pegar tudo abaixo do caminho.
                 *     Ex.: /user/v1/**      -> /user/v1/me, /user/v1/5 etc.
                 *
                 * Se a geral vier primeiro, a específica nunca é usada.
                 */
                .authorizeHttpRequests(auth -> auth
                        // ROTAS PÚBLICAS: acessíveis sem login.
                        .requestMatchers("/auth/signin").permitAll()
                        // Renovação: pública porque o access token pode já ter expirado; quem autoriza é o refresh token.
                        .requestMatchers(HttpMethod.POST, "/auth/refresh").permitAll()
                        // Logout: pública pelo mesmo motivo; quem autoriza é o refresh token.
                        .requestMatchers(HttpMethod.POST, "/auth/logout").permitAll()
                        .requestMatchers(HttpMethod.POST, "/user/v1").permitAll() // cadastro
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()

                        /*
                         * ROTA ESPECÍFICA: /user/v1/me
                         * Rota exata; não inclui subrotas (/**).
                         *
                         * "Meus dados": rota para acessar os dados do próprio usuário logado.
                         *
                         * Qualquer usuário autenticado (COMMON_USER, MANAGER ou ADMIN) pode usar
                         * /user/v1/me, sem precisar de uma permissão específica. O service garante
                         * que o usuário acesse somente os próprios dados: identifica o usuário pelo
                         * token e não usa um ID enviado pelo cliente.
                         *
                         * Esta regra deve ficar acima das regras gerais para /user/v1/**, definidas
                         * logo abaixo. O Spring Security aplica a primeira regra que corresponde
                         * à requisição. Se a regra que exige ADMIN vier antes, ela poderá capturar
                         * /me, e um usuário COMMON_USER receberá 403 Forbidden.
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

                        // 1. Regra para GET em /user/v1/**: ADMIN ou MANAGER podem consultar usuários.
                        //    Inclui, por exemplo, listagem e busca por ID.
                        .requestMatchers(HttpMethod.GET, "/user/v1/**")
                        .hasAnyAuthority(
                                PermissionType.ADMIN.name(),
                                PermissionType.MANAGER.name()
                        )

                        // 2. Regra para os demais métodos em /user/v1/**: apenas ADMIN pode acessá-los.
                        //    Inclui, por exemplo, POST, PUT, PATCH e DELETE.
                        .requestMatchers("/user/v1/**")
                        .hasAuthority(PermissionType.ADMIN.name())

                        /*
                         * NOVAS REGRAS DE PERMISSÃO
                         * Adicione aqui, da mais específica para a mais geral.
                         */

                        // Qualquer outra requisição que não correspondeu às regras acima exige autenticação.
                        // O usuário precisa estar logado, mas esta regra não exige uma autoridade específica.
                        .anyRequest().authenticated()
                )
                // Adiciona o filtro JWT antes do filtro padrão de autenticação por usuário e senha.
                // Assim, o JwtTokenFilter pode ler o token Bearer da requisição, validá-lo e,
                // se for válido, colocar a autenticação do usuário no contexto do Spring Security.
                .addFilterBefore(
                        new JwtTokenFilter(tokenProvider),
                        UsernamePasswordAuthenticationFilter.class
                )
                .build();
    }
}