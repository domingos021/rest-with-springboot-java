# 🔐 Autenticação com JWT e Spring Security

> Guia completo, organizado por conceito, para entender **e** implementar autenticação stateless com **JSON Web Token (JWT)** em uma API REST com **Spring Boot 3 / Spring Security 6+**.

![Java](https://img.shields.io/badge/Java-21-orange?style=flat-square&logo=openjdk)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.x-6DB33F?style=flat-square&logo=springboot)
![Spring Security](https://img.shields.io/badge/Spring%20Security-6.x-6DB33F?style=flat-square&logo=springsecurity)
![JWT](https://img.shields.io/badge/JWT-jjwt%200.12-black?style=flat-square&logo=jsonwebtokens)

---

## 📚 Sumário

1. [Autenticação × Autorização](#1--autenticação--autorização)
2. [Stateful × Stateless](#2--stateful--stateless)
3. [O que é um JWT](#3--o-que-é-um-jwt)
4. [O fluxo completo de autenticação](#4--o-fluxo-completo-de-autenticação)
5. [Dependências (pom.xml)](#5--dependências-pomxml)
6. [Configuração (application.yml)](#6--configuração-applicationyml)
7. [Arquitetura do Spring Security](#7--arquitetura-do-spring-security)
8. [Estrutura de pacotes do projeto](#8--estrutura-de-pacotes-do-projeto)
9. [A entidade User (UserDetails)](#9--a-entidade-user-userdetails)
10. [UserDetailsService](#10--userdetailsservice)
11. [JwtService — gerar e validar tokens](#11--jwtservice--gerar-e-validar-tokens)
12. [JwtAuthenticationFilter](#12--jwtauthenticationfilter)
13. [SecurityConfig — a configuração central](#13--securityconfig--a-configuração-central)
14. [DTOs, AuthService e AuthController](#14--dtos-authservice-e-authcontroller)
15. [Tratando erros 401 e 403](#15--tratando-erros-401-e-403)
16. [Autorização por roles](#16--autorização-por-roles)
17. [Refresh Token](#17--refresh-token)
18. [Testando a API](#18--testando-a-api)
19. [Boas práticas de segurança](#19--boas-práticas-de-segurança)
20. [Glossário rápido](#20--glossário-rápido)

---

## 1. 🪪 Autenticação × Autorização

São dois conceitos diferentes e que sempre andam juntos:

| Conceito | Pergunta que responde | Exemplo | Erro HTTP quando falha |
|---|---|---|---|
| **Autenticação** | *"Quem é você?"* | Login com e-mail e senha | `401 Unauthorized` |
| **Autorização** | *"O que você pode fazer?"* | Só `ADMIN` pode deletar produtos | `403 Forbidden` |

> 💡 **Regra mental:** primeiro o sistema descobre **quem** você é (autenticação), depois decide **o que** você pode acessar (autorização).

---

## 2. 🔄 Stateful × Stateless

### Stateful (sessão tradicional)

O servidor guarda a sessão do usuário em memória e devolve um cookie `JSESSIONID`.

```
Cliente ──login──▶ Servidor (cria sessão em memória)
Cliente ◀─cookie── JSESSIONID=ABC123
Cliente ──request + cookie──▶ Servidor (procura a sessão ABC123)
```

**Problema:** se você tiver 3 instâncias da API (ex.: em containers Docker), a sessão criada na instância 1 não existe na instância 2.

### Stateless (JWT)

O servidor **não guarda nada**. Toda a informação necessária vai **dentro do token**, assinado digitalmente.

```
Cliente ──login──▶ Servidor (gera e assina o token)
Cliente ◀─token── eyJhbGciOi...
Cliente ──request + "Authorization: Bearer eyJ..."──▶ Servidor (valida a assinatura)
```

| Característica | Sessão (Stateful) | JWT (Stateless) |
|---|---|---|
| Onde fica o estado | No servidor | No token (cliente) |
| Escalabilidade horizontal | Difícil | Fácil |
| Revogar acesso imediatamente | Fácil (apaga a sessão) | Difícil (token vale até expirar) |
| Ideal para | Apps web monolíticos | APIs REST, SPAs, mobile, microsserviços |

---

## 3. 🧩 O que é um JWT

**JWT (JSON Web Token)** é um padrão aberto ([RFC 7519](https://datatracker.ietf.org/doc/html/rfc7519)) para transmitir informações de forma compacta e **verificável**.

### Estrutura: três partes separadas por ponto

```
eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJkb21pbmdvc0BlbWFpbC5jb20iLCJyb2xlIjoiVVNFUiJ9.4f9Kx...
└──────── HEADER ────┘ └──────────────────── PAYLOAD ──────────────────────────┘ └ SIGNATURE ┘
```

#### 🔹 Header — *como* o token foi assinado

```json
{
  "alg": "HS256",
  "typ": "JWT"
}
```

#### 🔹 Payload — *as informações* (chamadas de **claims**)

```json
{
  "sub": "domingos@email.com",
  "role": "USER",
  "iat": 1765468800,
  "exp": 1765472400
}
```

| Claim | Significado |
|---|---|
| `sub` (subject) | Identificador do usuário (geralmente e-mail ou id) |
| `iat` (issued at) | Quando o token foi emitido |
| `exp` (expiration) | Quando o token expira |
| `iss` (issuer) | Quem emitiu o token |
| Customizadas | Qualquer dado extra, ex.: `role` |

#### 🔹 Signature — *a garantia* de que ninguém alterou o token

```
HMACSHA256(
  base64Url(header) + "." + base64Url(payload),
  SECRET_KEY
)
```

> ⚠️ **Importante:** o payload é apenas **codificado em Base64**, **não criptografado**. Qualquer pessoa pode ler o conteúdo em [jwt.io](https://jwt.io). **Nunca coloque senhas ou dados sensíveis no token.** A assinatura garante a **integridade** (ninguém alterou), não o **sigilo**.

---

## 4. 🗺️ O fluxo completo de autenticação

```mermaid
sequenceDiagram
    autonumber
    participant C as Cliente
    participant F as JwtAuthenticationFilter
    participant A as AuthController
    participant AM as AuthenticationManager
    participant J as JwtService
    participant R as Recurso Protegido

    Note over C,A: 🔑 Fase 1 — Login
    C->>A: POST /api/auth/login {email, senha}
    A->>AM: authenticate(email, senha)
    AM-->>A: Usuário autenticado ✅
    A->>J: generateToken(user)
    J-->>A: eyJhbGciOi...
    A-->>C: 200 OK { "token": "eyJ..." }

    Note over C,R: 🛡️ Fase 2 — Acesso a recurso protegido
    C->>F: GET /api/products  (Authorization: Bearer eyJ...)
    F->>J: isTokenValid(token)?
    J-->>F: válido ✅
    F->>F: Preenche o SecurityContext
    F->>R: segue a requisição
    R-->>C: 200 OK [ produtos ]
```

**Em palavras:**

1. O cliente envia e-mail e senha para `/api/auth/login`.
2. O `AuthenticationManager` confere as credenciais no banco (com a senha criptografada).
3. Se estiverem corretas, o `JwtService` gera um token assinado.
4. O cliente guarda o token e o envia em **todas** as requisições seguintes no header `Authorization: Bearer <token>`.
5. O `JwtAuthenticationFilter` intercepta cada requisição, valida o token e informa ao Spring quem é o usuário.

---

## 5. 📦 Dependências (pom.xml)

```xml
<parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>3.5.0</version> <!-- use a versão estável mais recente -->
    <relativePath/>
</parent>

<properties>
    <java.version>21</java.version>
    <jjwt.version>0.12.6</jjwt.version>
</properties>

<dependencies>
    <!-- 🌐 API REST -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-web</artifactId>
    </dependency>

    <!-- 🔐 Spring Security -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-security</artifactId>
    </dependency>

    <!-- 🗄️ Persistência -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-data-jpa</artifactId>
    </dependency>
    <dependency>
        <groupId>org.postgresql</groupId>
        <artifactId>postgresql</artifactId>
        <scope>runtime</scope>
    </dependency>

    <!-- ✅ Validação dos DTOs (@NotBlank, @Email...) -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-validation</artifactId>
    </dependency>

    <!-- 🪙 JWT (biblioteca jjwt — dividida em 3 módulos) -->
    <dependency>
        <groupId>io.jsonwebtoken</groupId>
        <artifactId>jjwt-api</artifactId>
        <version>${jjwt.version}</version>
    </dependency>
    <dependency>
        <groupId>io.jsonwebtoken</groupId>
        <artifactId>jjwt-impl</artifactId>
        <version>${jjwt.version}</version>
        <scope>runtime</scope>
    </dependency>
    <dependency>
        <groupId>io.jsonwebtoken</groupId>
        <artifactId>jjwt-jackson</artifactId>
        <version>${jjwt.version}</version>
        <scope>runtime</scope>
    </dependency>

    <!-- 🧪 Testes -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-test</artifactId>
        <scope>test</scope>
    </dependency>
    <dependency>
        <groupId>org.springframework.security</groupId>
        <artifactId>spring-security-test</artifactId>
        <scope>test</scope>
    </dependency>
</dependencies>
```

| Dependência | Para que serve |
|---|---|
| `spring-boot-starter-security` | Filtros de segurança, `PasswordEncoder`, `AuthenticationManager` |
| `jjwt-api` | Interfaces que você usa no código (`Jwts`, `Claims`) |
| `jjwt-impl` | Implementação interna (só em runtime) |
| `jjwt-jackson` | Serializa o payload em JSON usando Jackson |
| `spring-boot-starter-validation` | Valida os dados de entrada do login/registro |

> 💡 Assim que você adiciona `spring-boot-starter-security`, **todos** os endpoints passam a exigir autenticação automaticamente. É por isso que precisamos de uma configuração própria.

---

## 6. ⚙️ Configuração (application.yml)

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/meu_banco
    username: ${DB_USER:postgres}
    password: ${DB_PASSWORD:postgres}
  jpa:
    hibernate:
      ddl-auto: validate   # com Flyway, o schema é controlado pelas migrations
    open-in-view: false

security:
  jwt:
    # Chave em Base64 com no mínimo 256 bits (32 bytes) para HS256
    # Gere uma com:  openssl rand -base64 32
    secret-key: ${JWT_SECRET}
    expiration: 3600000          # 1 hora (em milissegundos)
    refresh-expiration: 604800000 # 7 dias
```

E uma classe para ler essas propriedades de forma tipada:

```java
package com.exemplo.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "security.jwt")
public record JwtProperties(
        String secretKey,
        long expiration,
        long refreshExpiration
) {}
```

Ative-a na classe principal:

```java
@SpringBootApplication
@ConfigurationPropertiesScan
public class ApiApplication {
    public static void main(String[] args) {
        SpringApplication.run(ApiApplication.class, args);
    }
}
```

> 🔒 **Nunca** coloque a chave secreta direto no código ou no Git. Use variáveis de ambiente (no Docker: seção `environment` do `docker-compose.yml` ou um arquivo `.env` fora do versionamento).

---

## 7. 🏛️ Arquitetura do Spring Security

O Spring Security funciona como uma **corrente de filtros** (*Security Filter Chain*) que fica **antes** dos seus controllers.

```mermaid
flowchart LR
    A[Requisição HTTP] --> B[CorsFilter]
    B --> C[JwtAuthenticationFilter<br/><i>nosso filtro</i>]
    C --> D[UsernamePasswordAuthenticationFilter]
    D --> E[ExceptionTranslationFilter]
    E --> F[AuthorizationFilter]
    F --> G[DispatcherServlet]
    G --> H[Controller]

    style C fill:#6DB33F,color:#fff
```

### Os componentes principais

| Componente | Papel | Analogia |
|---|---|---|
| **SecurityFilterChain** | Define as regras: rotas públicas, protegidas, filtros | O regulamento do prédio |
| **AuthenticationManager** | Coordena o processo de autenticação | O gerente da portaria |
| **AuthenticationProvider** | Executa a verificação real (ex.: `DaoAuthenticationProvider`) | O porteiro que confere o documento |
| **UserDetailsService** | Busca o usuário no banco | O arquivo de cadastro dos moradores |
| **UserDetails** | Representa o usuário para o Spring | A ficha do morador |
| **PasswordEncoder** | Criptografa e compara senhas (BCrypt) | O cofre das senhas |
| **SecurityContextHolder** | Guarda quem está autenticado **na requisição atual** | O crachá visível durante a visita |

---

## 8. 📁 Estrutura de pacotes do projeto

```
src/main/java/com/exemplo/api
├── ApiApplication.java
├── config
│   ├── JwtProperties.java
│   └── SecurityConfig.java
├── security
│   ├── JwtService.java
│   ├── JwtAuthenticationFilter.java
│   ├── CustomAuthenticationEntryPoint.java
│   └── CustomAccessDeniedHandler.java
├── auth
│   ├── AuthController.java
│   ├── AuthService.java
│   └── dto
│       ├── LoginRequest.java
│       ├── RegisterRequest.java
│       └── AuthResponse.java
└── user
    ├── User.java
    ├── Role.java
    ├── UserRepository.java
    └── CustomUserDetailsService.java
```

---

## 9. 👤 A entidade User (UserDetails)

O Spring Security não conhece a sua entidade. Ele conhece a interface **`UserDetails`**. Por isso, a entidade a implementa.

### Role.java

```java
package com.exemplo.api.user;

public enum Role {
    USER,
    ADMIN
}
```

### User.java

```java
package com.exemplo.api.user;

import jakarta.persistence.*;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

@Entity
@Table(name = "users")
public class User implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String password; // sempre armazenada com BCrypt

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    protected User() {} // exigido pelo JPA

    public User(String name, String email, String password, Role role) {
        this.name = name;
        this.email = email;
        this.password = password;
        this.role = role;
    }

    // ===== Métodos exigidos por UserDetails =====

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        // O prefixo "ROLE_" é a convenção usada por hasRole("ADMIN")
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getUsername() {
        return email; // o "login" do usuário é o e-mail
    }

    @Override
    public String getPassword() {
        return password;
    }

    // isAccountNonExpired, isAccountNonLocked, isCredentialsNonExpired
    // e isEnabled já retornam true por padrão (métodos default).

    public Long getId() { return id; }
    public String getName() { return name; }
    public Role getRole() { return role; }
}
```

### UserRepository.java

```java
package com.exemplo.api.user;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
}
```

### 🗄️ Migrations Flyway

As tabelas de segurança são criadas por migrations, na pasta `src/main/resources/db/migration`.

> 📌 **Numeração:** continue a sequência que já existe no projeto. Se a última for `V10__...`, a próxima é `V11__...`. O Flyway **nunca** reexecuta uma migration já aplicada, então não altere arquivos antigos: crie sempre um novo.

#### 1️⃣ Tabela `permission`

Guarda as **permissões** (perfis) que podem ser atribuídas aos usuários, como `ADMIN`, `MANAGER` e `COMMON_USER`.

```sql
-- V11__create_table_permission.sql
CREATE TABLE IF NOT EXISTS permission (
    id          BIGSERIAL    PRIMARY KEY,
    description VARCHAR(255)
);
```

| Coluna | Tipo | Para que serve |
|---|---|---|
| `id` | `BIGSERIAL` | Chave primária com auto incremento |
| `description` | `VARCHAR(255)` | Nome da permissão (ex.: `ADMIN`) |

<details>
<summary>🔁 <b>MySQL → PostgreSQL:</b> o que mudou em relação ao código da aula</summary>

O professor escreveu a migration em **MySQL**. Como o projeto usa **PostgreSQL**, a sintaxe foi adaptada:

| MySQL (aula) | PostgreSQL (projeto) | Motivo |
|---|---|---|
| `` `permission` `` (crases) | `permission` | Crases só existem no MySQL. No Postgres, nomes simples dispensam aspas. |
| `bigint(20) NOT NULL AUTO_INCREMENT` | `BIGSERIAL` | `BIGSERIAL` = `BIGINT` + sequência automática + `NOT NULL` |
| `PRIMARY KEY (id)` no fim | `PRIMARY KEY` na coluna | Mesmo resultado, forma mais enxuta |
| `DEFAULT NULL` | *(omitido)* | Colunas já aceitam `NULL` por padrão |
| `ENGINE=InnoDB` | *(removido)* | Motor de armazenamento é conceito exclusivo do MySQL |

</details>

---

## 10. 🔎 UserDetailsService

É a "ponte" entre o Spring Security e o seu banco de dados. O Spring chama `loadUserByUsername` sempre que precisa buscar um usuário.

```java
package com.exemplo.api.user;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado"));
    }
}
```

---

## 11. 🪙 JwtService — gerar e validar tokens

Responsabilidade única: **criar**, **ler** e **validar** tokens.

```java
package com.exemplo.api.security;

import com.exemplo.api.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.Map;
import java.util.function.Function;

@Service
public class JwtService {

    private final JwtProperties properties;
    private final SecretKey signingKey;

    public JwtService(JwtProperties properties) {
        this.properties = properties;
        this.signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(properties.secretKey()));
    }

    // ==================== GERAÇÃO ====================

    public String generateToken(UserDetails user) {
        return generateToken(Map.of(), user, properties.expiration());
    }

    public String generateRefreshToken(UserDetails user) {
        return generateToken(Map.of("type", "refresh"), user, properties.refreshExpiration());
    }

    private String generateToken(Map<String, Object> extraClaims, UserDetails user, long expirationMs) {
        long now = System.currentTimeMillis();

        return Jwts.builder()
                .claims(extraClaims)
                .subject(user.getUsername())
                .claim("roles", user.getAuthorities().stream()
                        .map(a -> a.getAuthority())
                        .toList())
                .issuedAt(new Date(now))
                .expiration(new Date(now + expirationMs))
                .signWith(signingKey)          // algoritmo inferido pela chave (HS256+)
                .compact();
    }

    // ==================== LEITURA ====================

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public <T> T extractClaim(String token, Function<Claims, T> resolver) {
        return resolver.apply(extractAllClaims(token));
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)        // valida a assinatura
                .build()
                .parseSignedClaims(token)      // lança exceção se inválido/expirado
                .getPayload();
    }

    // ==================== VALIDAÇÃO ====================

    public boolean isTokenValid(String token, UserDetails user) {
        try {
            String username = extractUsername(token);
            return username.equals(user.getUsername()) && !isTokenExpired(token);
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    private boolean isTokenExpired(String token) {
        return extractClaim(token, Claims::getExpiration).before(new Date());
    }
}
```

### O que acontece por trás

| Método | O que faz |
|---|---|
| `signWith(key)` | Calcula a assinatura usando a chave secreta |
| `verifyWith(key)` | Recalcula a assinatura e compara com a do token |
| `parseSignedClaims` | Lança `ExpiredJwtException`, `SignatureException`, `MalformedJwtException`… quando há problema |

---

## 12. 🛡️ JwtAuthenticationFilter

É o coração da autenticação stateless. Ele roda **uma vez por requisição** e faz:

1. Lê o header `Authorization`.
2. Extrai o token após `Bearer `.
3. Valida o token.
4. Se válido, coloca o usuário no `SecurityContext`.

```java
package com.exemplo.api.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import io.jsonwebtoken.JwtException;
import org.springframework.http.HttpHeaders;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;

    public JwtAuthenticationFilter(JwtService jwtService, UserDetailsService userDetailsService) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);

        // 1️⃣ Sem token? Segue o fluxo — o Spring decide depois se a rota é pública.
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(BEARER_PREFIX.length());

        try {
            String email = jwtService.extractUsername(token);

            // 2️⃣ Só autentica se ainda não houver ninguém autenticado nesta requisição
            if (email != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                UserDetails user = userDetailsService.loadUserByUsername(email);

                // 3️⃣ Token válido → registra o usuário no SecurityContext
                if (jwtService.isTokenValid(token, user)) {
                    var authToken = new UsernamePasswordAuthenticationToken(
                            user, null, user.getAuthorities());
                    authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authToken);
                }
            }
        } catch (JwtException | IllegalArgumentException e) {
            // Token inválido/expirado: não autentica. O EntryPoint responderá 401.
        }

        filterChain.doFilter(request, response);
    }
}
```

> 💡 **Por que `OncePerRequestFilter`?** Garante que o filtro execute uma única vez por requisição, mesmo em encaminhamentos internos (*forwards*).

---

## 13. 🧱 SecurityConfig — a configuração central

Aqui juntamos todas as peças.

```java
package com.exemplo.api.config;

import com.exemplo.api.security.CustomAccessDeniedHandler;
import com.exemplo.api.security.CustomAuthenticationEntryPoint;
import com.exemplo.api.security.JwtAuthenticationFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableMethodSecurity // habilita @PreAuthorize nos métodos
public class SecurityConfig {

    private static final String[] PUBLIC_ENDPOINTS = {
            "/api/auth/**",
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/actuator/health"
    };

    private final JwtAuthenticationFilter jwtAuthFilter;
    private final CustomAuthenticationEntryPoint authenticationEntryPoint;
    private final CustomAccessDeniedHandler accessDeniedHandler;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthFilter,
                          CustomAuthenticationEntryPoint authenticationEntryPoint,
                          CustomAccessDeniedHandler accessDeniedHandler) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   AuthenticationProvider authenticationProvider)
            throws Exception {
        return http
                // 1. CSRF desativado: API stateless sem cookies de sessão
                .csrf(AbstractHttpConfigurer::disable)

                // 2. Regras de acesso — da mais específica para a mais genérica
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/products/**").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated()
                )

                // 3. Sem sessão HTTP: cada requisição se autentica pelo token
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // 4. Respostas padronizadas para 401 e 403
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))

                // 5. Provedor que valida e-mail + senha no banco
                .authenticationProvider(authenticationProvider)

                // 6. Nosso filtro JWT roda ANTES do filtro padrão de login
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)

                .build();
    }

    @Bean
    public AuthenticationProvider authenticationProvider(UserDetailsService userDetailsService,
                                                         PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config)
            throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
```

### Entendendo cada bloco

| Bloco | Por quê |
|---|---|
| `csrf.disable()` | CSRF explora cookies enviados automaticamente. Com token no header, o ataque não se aplica. |
| `authorizeHttpRequests` | Define quem acessa o quê. A **ordem importa**: a primeira regra que casar vence. |
| `STATELESS` | Impede o Spring de criar `HttpSession`. |
| `addFilterBefore` | Garante que o usuário já esteja no contexto antes das verificações de autorização. |
| `BCryptPasswordEncoder` | Hash lento e com *salt* automático — o padrão de mercado para senhas. |

---

## 14. 📨 DTOs, AuthService e AuthController

### DTOs (records)

```java
package com.exemplo.api.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank String name,
        @NotBlank @Email String email,
        @NotBlank @Size(min = 8, message = "A senha deve ter no mínimo 8 caracteres") String password
) {}
```

```java
public record LoginRequest(
        @NotBlank @Email String email,
        @NotBlank String password
) {}
```

```java
public record AuthResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn
) {
    public static AuthResponse bearer(String access, String refresh, long expiresInMs) {
        return new AuthResponse(access, refresh, "Bearer", expiresInMs / 1000);
    }
}
```

### AuthService

```java
package com.exemplo.api.auth;

import com.exemplo.api.auth.dto.*;
import com.exemplo.api.config.JwtProperties;
import com.exemplo.api.security.JwtService;
import com.exemplo.api.user.*;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager,
                       JwtService jwtService,
                       JwtProperties jwtProperties) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.jwtProperties = jwtProperties;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new IllegalArgumentException("E-mail já cadastrado");
        }

        User user = new User(
                request.name(),
                request.email(),
                passwordEncoder.encode(request.password()), // 🔒 nunca salve a senha pura
                Role.USER
        );
        userRepository.save(user);

        return buildResponse(user);
    }

    public AuthResponse login(LoginRequest request) {
        // Lança BadCredentialsException se e-mail/senha estiverem errados
        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email(), request.password()));

        User user = (User) auth.getPrincipal();
        return buildResponse(user);
    }

    private AuthResponse buildResponse(User user) {
        return AuthResponse.bearer(
                jwtService.generateToken(user),
                jwtService.generateRefreshToken(user),
                jwtProperties.expiration()
        );
    }
}
```

### AuthController

```java
package com.exemplo.api.auth;

import com.exemplo.api.auth.dto.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }
}
```

### Pegando o usuário logado em qualquer controller

```java
@GetMapping("/api/users/me")
public ResponseEntity<Map<String, Object>> me(@AuthenticationPrincipal User user) {
    return ResponseEntity.ok(Map.of(
            "id", user.getId(),
            "name", user.getName(),
            "email", user.getUsername(),
            "role", user.getRole()
    ));
}
```

> 💡 `@AuthenticationPrincipal` injeta direto o objeto que o filtro colocou no `SecurityContext`.

---

## 15. 🚫 Tratando erros 401 e 403

Sem isso, o Spring devolve respostas vazias ou genéricas. Com isso, sua API responde JSON padronizado.

### 401 — não autenticado

```java
package com.exemplo.api.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;

@Component
public class CustomAuthenticationEntryPoint implements AuthenticationEntryPoint {

    @Override
    public void commence(HttpServletRequest request,
                         HttpServletResponse response,
                         AuthenticationException ex) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("""
                {
                  "timestamp": "%s",
                  "status": 401,
                  "error": "Unauthorized",
                  "message": "Token ausente, inválido ou expirado",
                  "path": "%s"
                }
                """.formatted(Instant.now(), request.getRequestURI()));
    }
}
```

### 403 — autenticado, mas sem permissão

```java
package com.exemplo.api.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;

@Component
public class CustomAccessDeniedHandler implements AccessDeniedHandler {

    @Override
    public void handle(HttpServletRequest request,
                       HttpServletResponse response,
                       AccessDeniedException ex) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("""
                {
                  "timestamp": "%s",
                  "status": 403,
                  "error": "Forbidden",
                  "message": "Você não tem permissão para acessar este recurso",
                  "path": "%s"
                }
                """.formatted(Instant.now(), request.getRequestURI()));
    }
}
```

### Login inválido (no `@RestControllerAdvice`)

```java
@ExceptionHandler(BadCredentialsException.class)
public ResponseEntity<Map<String, Object>> handleBadCredentials(BadCredentialsException ex) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
            .body(Map.of("status", 401, "message", "E-mail ou senha inválidos"));
}
```

> 🔒 Use **a mesma mensagem** para e-mail inexistente e senha errada. Assim, um atacante não descobre quais e-mails estão cadastrados.

---

## 16. 👮 Autorização por roles

Existem duas formas complementares de proteger recursos.

### a) Por URL — no `SecurityConfig`

```java
.authorizeHttpRequests(auth -> auth
        .requestMatchers("/api/admin/**").hasRole("ADMIN")
        .requestMatchers(HttpMethod.DELETE, "/api/products/**").hasRole("ADMIN")
        .requestMatchers("/api/orders/**").hasAnyRole("USER", "ADMIN")
        .anyRequest().authenticated()
)
```

### b) Por método — com `@PreAuthorize`

Requer `@EnableMethodSecurity` (já incluído no `SecurityConfig`).

```java
@RestController
@RequestMapping("/api/products")
public class ProductController {

    @GetMapping
    public List<ProductResponse> findAll() { ... }          // público (liberado na config)

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse create(@RequestBody ProductRequest req) { ... }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(@PathVariable Long id) { ... }
}
```

### Regras de ouro

| Expressão | Significado |
|---|---|
| `hasRole('ADMIN')` | Procura a authority **`ROLE_ADMIN`** (o prefixo é adicionado automaticamente) |
| `hasAuthority('ROLE_ADMIN')` | Procura exatamente a string informada |
| `hasAnyRole('USER','ADMIN')` | Qualquer uma das roles |
| `isAuthenticated()` | Qualquer usuário logado |
| `#id == authentication.principal.id` | Só o próprio dono do recurso |

---

## 17. ♻️ Refresh Token

### O problema

- Token de **longa duração** → se for roubado, o atacante tem acesso por muito tempo.
- Token de **curta duração** → o usuário precisa logar toda hora.

### A solução: dois tokens

| Token | Duração | Uso |
|---|---|---|
| **Access Token** | Curta (15 min – 1 h) | Enviado em toda requisição |
| **Refresh Token** | Longa (7 – 30 dias) | Usado **apenas** para obter um novo access token |

```mermaid
sequenceDiagram
    participant C as Cliente
    participant API as API

    C->>API: GET /api/orders (access token expirado)
    API-->>C: 401 Unauthorized
    C->>API: POST /api/auth/refresh { refreshToken }
    API-->>C: 200 { novo accessToken }
    C->>API: GET /api/orders (novo access token)
    API-->>C: 200 OK
```

### Endpoint de refresh

```java
public record RefreshRequest(@NotBlank String refreshToken) {}
```

```java
// AuthService
public AuthResponse refresh(RefreshRequest request) {
    String token = request.refreshToken();
    String email = jwtService.extractUsername(token);
    String type = jwtService.extractClaim(token, c -> c.get("type", String.class));

    User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new BadCredentialsException("Refresh token inválido"));

    if (!"refresh".equals(type) || !jwtService.isTokenValid(token, user)) {
        throw new BadCredentialsException("Refresh token inválido");
    }

    return AuthResponse.bearer(
            jwtService.generateToken(user),
            token, // mantém o mesmo refresh token
            jwtProperties.expiration()
    );
}
```

```java
// AuthController
@PostMapping("/refresh")
public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshRequest request) {
    return ResponseEntity.ok(authService.refresh(request));
}
```

> 🏆 **Nível profissional:** salve os refresh tokens no banco (tabela `refresh_tokens`) para poder **revogá-los** no logout e aplicar **rotação** (cada uso gera um novo refresh token e invalida o anterior).

---

## 18. 🧪 Testando a API

### Com cURL

**1. Registrar**

```bash
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"name":"Domingos","email":"domingos@email.com","password":"senhaForte123"}'
```

**2. Login**

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"domingos@email.com","password":"senhaForte123"}'
```

Resposta:

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "refreshToken": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "expiresIn": 3600
}
```

**3. Acessar rota protegida**

```bash
curl http://localhost:8080/api/users/me \
  -H "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9..."
```

### Resultados esperados

| Cenário | Status |
|---|---|
| Rota pública sem token | `200 OK` |
| Rota protegida sem token | `401 Unauthorized` |
| Token expirado ou adulterado | `401 Unauthorized` |
| `USER` acessando rota de `ADMIN` | `403 Forbidden` |
| Token válido com a role correta | `200 OK` |

### Teste automatizado (MockMvc)

```java
@SpringBootTest
@AutoConfigureMockMvc
class SecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void deveRetornar401SemToken() throws Exception {
        mockMvc.perform(get("/api/users/me"))
               .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "USER")
    void deveRetornar403ParaUsuarioComumEmRotaAdmin() throws Exception {
        mockMvc.perform(get("/api/admin/dashboard"))
               .andExpect(status().isForbidden());
    }
}
```

---

## 19. ✅ Boas práticas de segurança

| # | Prática | Por quê |
|---|---|---|
| 1 | **Chave secreta forte** (≥ 256 bits) em variável de ambiente | Chave fraca permite forjar tokens |
| 2 | **Access token curto** (15 min – 1 h) | Limita o estrago se for roubado |
| 3 | **Sempre HTTPS** em produção | O token trafega no header e pode ser interceptado |
| 4 | **Nada sensível no payload** | O payload é legível por qualquer pessoa |
| 5 | **BCrypt** para senhas | Hash lento, com *salt*, resistente a força bruta |
| 6 | **Mensagens genéricas** no login | Evita enumeração de usuários |
| 7 | **Refresh token revogável** e com rotação | Permite logout real |
| 8 | **Configurar CORS** explicitamente | Só front-ends confiáveis devem chamar a API |
| 9 | **Rate limiting** no `/login` | Dificulta ataques de força bruta |
| 10 | **Logar falhas** de autenticação (sem logar tokens ou senhas) | Auditoria e detecção de ataques |

### Bônus: configuração de CORS

```java
@Bean
public CorsConfigurationSource corsConfigurationSource() {
    CorsConfiguration config = new CorsConfiguration();
    config.setAllowedOrigins(List.of("http://localhost:3000", "https://meusite.com"));
    config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
    config.setAllowedHeaders(List.of("Authorization", "Content-Type"));

    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", config);
    return source;
}
```

E no `securityFilterChain`: `.cors(Customizer.withDefaults())`.

---

## 20. 📖 Glossário rápido

| Termo | Definição |
|---|---|
| **JWT** | Token compacto e assinado que carrega informações (claims) do usuário |
| **Claim** | Cada informação dentro do payload (`sub`, `exp`, `roles`…) |
| **Bearer** | Esquema do header `Authorization`: "quem porta este token tem acesso" |
| **Stateless** | O servidor não guarda estado de sessão entre requisições |
| **SecurityFilterChain** | Sequência de filtros que processa toda requisição antes do controller |
| **SecurityContext** | Onde o Spring guarda o usuário autenticado da requisição atual |
| **UserDetails** | Contrato que representa um usuário para o Spring Security |
| **UserDetailsService** | Serviço que carrega o usuário a partir do banco |
| **AuthenticationManager** | Orquestra a verificação das credenciais |
| **GrantedAuthority** | Uma permissão ou role do usuário (ex.: `ROLE_ADMIN`) |
| **BCrypt** | Algoritmo de hash de senhas com *salt* e custo ajustável |
| **CSRF** | Ataque que explora cookies enviados automaticamente pelo navegador |
| **CORS** | Mecanismo do navegador que controla quais origens podem chamar sua API |

---

## 🎯 Resumo em uma imagem

```mermaid
flowchart TD
    A[👤 Usuário envia e-mail + senha] --> B[AuthController /login]
    B --> C[AuthenticationManager]
    C --> D[UserDetailsService busca no banco]
    D --> E{Senha confere?<br/>BCrypt}
    E -- Não --> F[❌ 401]
    E -- Sim --> G[JwtService gera token]
    G --> H[📦 Cliente guarda o token]
    H --> I[Requisição com Authorization: Bearer]
    I --> J[JwtAuthenticationFilter]
    J --> K{Token válido?}
    K -- Não --> F
    K -- Sim --> L[SecurityContext preenchido]
    L --> M{Tem a role necessária?}
    M -- Não --> N[⛔ 403]
    M -- Sim --> O[✅ Controller responde]
```

---

<p align="center">
  <b>Autenticação diz QUEM você é. Autorização diz O QUE você pode fazer. O JWT carrega essa resposta em cada requisição.</b>
</p>