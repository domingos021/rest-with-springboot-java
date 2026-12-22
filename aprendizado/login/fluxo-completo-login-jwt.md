# Fluxo completo de login com JWT

Este documento acompanha o login implementado no projeto, desde o pedido HTTP até a resposta com o token. Depois, mostra como o cliente usa esse token nas próximas requisições.

## Mapa visual do fluxo

O primeiro diagrama mostra as áreas envolvidas e a direção dos dados. Os diagramas seguintes detalham as chamadas e as decisões.

```mermaid
flowchart LR
    subgraph CLIENTE["① Cliente"]
        C1["Envia POST /auth/signin<br/>Email + Senha"]
        C2["Recebe TokenDTO<br/>guarda Token_de_acesso"]
        C3["Nas próximas chamadas<br/>envia Authorization: Bearer token"]
    end

    subgraph ENTRADA["② Entrada e segurança HTTP"]
        F["JwtTokenFilter<br/>procura Bearer token"]
        RULE["WebSecurityConfig<br/>/auth/signin = permitAll"]
    end

    subgraph LOGIN["③ Controller e regra de login"]
        CTRL["AuthController<br/>lê LoginDTO e valida @Valid"]
        SVC["AuthService<br/>chama authenticate(email, senha)"]
    end

    subgraph AUTH["④ Autenticação do usuário"]
        AM["AuthenticationManager"]
        UDS["UserDetailsServiceImpl<br/>normaliza o e-mail"]
        REPO["UserRepository"]
        DB[("PostgreSQL<br/>User + permissões")]
        CHECK["Verifica status da conta<br/>e senha com BCrypt"]
    end

    subgraph TOKEN["⑤ Criação da resposta"]
        JWT["JwtTokenProvider<br/>cria claims e assina JWT"]
        DTO["TokenDTO<br/>e-mail, datas e token"]
    end

    C1 --> F --> RULE --> CTRL --> SVC --> AM
    AM --> UDS --> REPO --> DB
    DB --> REPO --> UDS --> CHECK --> AM
    AM --> SVC --> JWT --> DTO --> C2
    C2 -. próxima requisição .-> C3

    classDef client fill:#e8f1ff,stroke:#2563eb,color:#102a56,stroke-width:2px
    classDef security fill:#fff4d6,stroke:#d97706,color:#542b00,stroke-width:2px
    classDef service fill:#e9f8ef,stroke:#15803d,color:#123b24,stroke-width:2px
    classDef data fill:#f1eaff,stroke:#7e22ce,color:#35105c,stroke-width:2px
    classDef token fill:#ffe8ec,stroke:#db2777,color:#5f1230,stroke-width:2px
    class C1,C2,C3 client
    class F,RULE security
    class CTRL,SVC,AM,CHECK service
    class UDS,REPO,DB data
    class JWT,DTO token
```

A autenticação responde à pergunta **“quem é este usuário e suas credenciais são válidas?”**. A autorização responde **“este usuário pode acessar esta rota?”**. O login autentica; as regras de rota e as authorities autorizam as chamadas posteriores.

## Login: chamadas e decisões

```mermaid
sequenceDiagram
    autonumber
    actor Cliente
    participant Filtro as JwtTokenFilter
    participant Seg as Spring Security
    participant Ctrl as AuthController
    participant Svc as AuthService
    participant AM as AuthenticationManager
    participant Provider as Provider de autenticação do Spring
    participant UDS as UserDetailsServiceImpl
    participant Repo as UserRepository
    participant DB as PostgreSQL
    participant BCrypt as BCryptPasswordEncoder
    participant JWT as JwtTokenProvider

    Cliente->>Filtro: POST /auth/signin + JSON
    Filtro->>JWT: resolveToken(request)
    alt Não veio Authorization: Bearer
        JWT-->>Filtro: null
        Filtro->>Seg: continua sem autenticação
    else Veio Bearer token
        JWT-->>Filtro: token extraído
        Filtro->>JWT: valida e tenta autenticar esse token
        JWT-->>Filtro: contexto autenticado ou sem autenticação
        Filtro->>Seg: continua a cadeia
    end
    Seg->>Seg: /auth/signin corresponde a permitAll()
    Seg->>Ctrl: encaminha o pedido
    Ctrl->>Ctrl: Jackson cria LoginDTO, @Valid verifica @NotBlank
    Ctrl->>Svc: signIn(loginDTO)
    Svc->>AM: authenticate(UsernamePasswordAuthenticationToken(email, senha))
    AM->>Provider: delega a autenticação
    Provider->>UDS: loadUserByUsername(email)
    UDS->>UDS: trim + minúsculas (Locale.ROOT)
    UDS->>Repo: findByEmail(email normalizado)
    Repo->>DB: consulta usuário e permissões
    DB-->>Repo: User e permissões
    Repo-->>UDS: Optional<User>
    UDS-->>Provider: User implementa UserDetails
    Provider->>Provider: verifica status da conta
    Provider->>BCrypt: compara senha enviada com hash salvo
    BCrypt-->>Provider: corresponde ou não corresponde
    Provider-->>AM: Authentication autenticado
    AM-->>Svc: Authentication autenticado
    Svc->>Svc: obtém principal e authorities
    Svc->>JWT: createAccessToken(username, roles)
    JWT->>JWT: claims + assinatura + compact()
    JWT-->>Svc: TokenDTO
    Svc-->>Ctrl: TokenDTO
    Ctrl-->>Cliente: 200 OK + TokenDTO
```

**Importante:** `permitAll()` deixa o pedido chegar ao login sem exigir um token anterior. Se o cliente mandar um Bearer por acaso, o filtro ainda pode examiná-lo; o login continua dependendo da validação de e-mail e senha feita pelo `AuthenticationManager`.

## 1. O cliente envia o login

A rota é formada por `@RequestMapping` e `@PostMapping` em `AuthController`:

```java
@RestController
@RequestMapping("/auth")
public class AuthController {

    @PostMapping(value = "/signin", ...)
    public ResponseEntity<TokenDTO> signIn(
            @Valid @RequestBody LoginDTO loginDTO) {
        return ResponseEntity.ok(service.signIn(loginDTO));
    }
}
```

A combinação forma:

```text
POST http://localhost:8080/auth/signin
```

Corpo de exemplo:

```json
{
  "Email": "domingosjovetecomum@gmail.com",
  "Senha": "minhaSenha123"
}
```

`@RequestBody` pede ao Spring/Jackson que leia o corpo e crie um `LoginDTO`. `@Valid` executa as validações desse DTO. As chaves JSON `Email` e `Senha` são ligadas aos campos Java `email` e `password` por `@JsonProperty`.

O DTO usa `@NotBlank`: os campos não podem estar ausentes, vazios ou conter somente espaços. Não usa `@Email` de propósito, segundo o comentário do projeto, para permitir logins antigos que talvez ainda não estejam no formato de endereço de e-mail.

Se o JSON estiver malformado ou a validação falhar, o pedido termina antes do service. O handler global devolve `400 Bad Request` no formato `ExceptionResponse`.

## 2. Segurança permite iniciar o login

Na `WebSecurityConfig`:

```java
.requestMatchers("/auth/signin").permitAll()
```

`permitAll()` significa que o usuário não precisa estar previamente autenticado para pedir autenticação. Isso é necessário: o usuário ainda está enviando as credenciais que serão verificadas. A aplicação também desativa HTTP Basic e o formulário padrão, desativa CSRF e usa `SessionCreationPolicy.STATELESS`. Assim, não mantém uma sessão de login no servidor; o cliente enviará o JWT em cada chamada protegida.

O `JwtTokenFilter` fica antes de `UsernamePasswordAuthenticationFilter` e roda uma vez por requisição. No login, normalmente não há cabeçalho Bearer, então o filtro segue sem criar autenticação. A regra pública permite que o pedido chegue ao controller.

## 3. Controller encaminha ao service

O controller faz o encaminhamento e transforma o retorno do service em `200 OK`:

```java
return ResponseEntity.ok(service.signIn(loginDTO));
```

Ele não compara a senha nem monta o JWT. Essas responsabilidades ficam no service e nos componentes de segurança.

## 4. Service pede a autenticação

O núcleo de `AuthService.signIn` é:

```java
Authentication authentication = authenticationManager.authenticate(
        new UsernamePasswordAuthenticationToken(
                dto.getEmail(),
                dto.getPassword()
        )
);
```

O `UsernamePasswordAuthenticationToken` de dois argumentos é o **pedido de autenticação**. Carrega o e-mail e a senha digitados; ainda não é o principal autenticado nem o JWT.

O `AuthenticationManager` vem de `AuthenticationConfiguration`. Ele delega a validação ao provider de autenticação configurado pelo Spring a partir dos beans disponíveis, incluindo `UserDetailsService` e `PasswordEncoder`.

Se o usuário não existir, a senha não corresponder ou a conta não puder autenticar, ocorre uma `AuthenticationException`. O método não chega à criação do JWT.

## 5. Spring carrega o usuário

`UserDetailsServiceImpl` implementa a busca por login:

```java
@Override
public UserDetails loadUserByUsername(String username) {
    String email = username.trim().toLowerCase(Locale.ROOT);

    return userRepository.findByEmail(email)
            .orElseThrow(() ->
                    new UsernameNotFoundException("User not found!"));
}
```

A normalização acontece aqui: `trim()` remove espaços das pontas, e `toLowerCase(Locale.ROOT)` converte para minúsculas sem depender do idioma do sistema. Isso permite procurar de forma consistente um endereço salvo em minúsculas. Depois, `UserRepository.findByEmail` consulta o banco. Se não encontrar o usuário, lança `UsernameNotFoundException`; se encontrar, devolve a entidade `User`.

A entidade `User` implementa `UserDetails` e fornece ao Spring o login e o hash armazenado:

```java
@Override
public String getUsername() {
    return this.email;
}

@Override
public String getPassword() {
    return this.password;
}
```

Neste projeto, o e-mail é o login. A relação `permissions` está configurada com `FetchType.EAGER`, então as permissões são carregadas junto com o usuário e podem ser retornadas por `getAuthorities()`.

## 6. Spring verifica status e senha

A configuração fornece este encoder:

```java
@Bean
public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
}
```

No cadastro, `UserService` guarda o resultado de `passwordEncoder.encode(dto.getPassword())`, nunca a senha em texto puro. No login, o provider configurado pelo Spring usa o encoder para conferir a senha digitada com o hash do banco. O hash não é decifrado; o BCrypt verifica a correspondência usando o salt e os dados incluídos no hash.

O provider também verifica os estados expostos pelo `UserDetails`: conta não expirada, não bloqueada, credenciais não expiradas e conta habilitada. Na entidade `User`, cada método retorna `false` se o `Boolean` for `false` ou `null`. Um estado não liberado pode impedir o login mesmo com senha correta.

## 7. O `Authentication` contém o principal

Se as verificações passam, `authenticate(...)` retorna um objeto `Authentication` autenticado. O service obtém o principal assim:

```java
UserDetails user =
        (UserDetails) authentication.getPrincipal();
```

O **principal** é quem foi autenticado. Neste fluxo, é a entidade `User` carregada por `UserDetailsServiceImpl`, tratada através da interface `UserDetails`.

O service coleta as authorities:

```java
List<String> roles = user.getAuthorities().stream()
        .map(GrantedAuthority::getAuthority)
        .toList();
```

`Permission` implementa `GrantedAuthority`; seu `getAuthority()` devolve `description`, como `ADMIN`, `MANAGER` ou `COMMON_USER`. Essas permissões vêm da associação do usuário no banco. O service não escolhe uma role durante o login. No cadastro normal, `UserService` atribui `COMMON_USER` como permissão padrão; as authorities efetivas usadas no login vêm do usuário carregado.

## 8. `JwtTokenProvider` cria o JWT

O service pede o token:

```java
return tokenProvider.createAccessToken(user.getUsername(), roles);
```

O provider captura o instante atual e calcula a expiração somando a propriedade `security.jwt.expire-length`, em milissegundos:

```java
Instant now = Instant.now();
Instant expiration = now.plusMillis(validityInMilliseconds);
```

Depois monta o token:

```java
String token = Jwts.builder()
        .subject(userName)
        .claim("roles", roles)
        .issuedAt(Date.from(now))
        .expiration(Date.from(expiration))
        .signWith(key)
        .compact();
```

- `subject` recebe o e-mail usado como login.
- `roles` recebe as authorities em formato de texto.
- `issuedAt` e `expiration` registram emissão e vencimento.
- `signWith(key)` assina o conteúdo usando a chave HMAC criada com `security.jwt.secret`.
- `compact()` produz a string JWT no formato `cabeçalho.payload.assinatura`.

A chave secreta não vai para o cliente. Fica no servidor para assinar e verificar tokens. O provider coloca o token e os metadados no `TokenDTO`:

```java
return new TokenDTO(userName, true, now, expiration, token);
```

## 9. Controller devolve a resposta

O controller responde `200 OK` com o `TokenDTO`:

```json
{
  "Email": "domingosjovetecomum@gmail.com",
  "Autenticado": true,
  "Criado_em": "...",
  "Expira_em": "...",
  "Token_de_acesso": "<JWT>"
}
```

Os nomes vêm de `@JsonProperty` em `TokenDTO`. O formato exato das datas depende da configuração de serialização do Jackson. O cliente guarda `Token_de_acesso` e o envia nas próximas requisições protegidas.

## 10. Uso do JWT em chamadas posteriores

O cliente envia o token assim:

```http
Authorization: Bearer <Token_de_acesso>
```

O caminho no `JwtTokenFilter` é:

```text
HttpServletRequest
  → JwtTokenProvider.resolveToken(request)
  → JwtTokenProvider.validateToken(token)
  → JwtTokenProvider.getAuthentication(token)
  → SecurityContextHolder.setAuthentication(authentication)
  → restante da cadeia de filtros e controller
```

```mermaid
flowchart LR
    subgraph CLIENTE["Cliente"]
        A["Chamada protegida"]
    end
    subgraph FILTRO["JwtTokenFilter"]
        B["resolveToken<br/>extrai o Bearer"]
        C{"validateToken<br/>assinatura + expiração ok?"}
        D["getAuthentication<br/>lê subject"]
        E["SecurityContextHolder<br/>guarda Authentication"]
    end
    subgraph DADOS["Carregamento atual do usuário"]
        F["UserDetailsServiceImpl"]
        G["UserRepository"]
        H[("PostgreSQL<br/>User + authorities")]
        I{"Conta liberada?"}
    end
    subgraph DECISAO["Autorização da rota"]
        J["WebSecurityConfig<br/>compara authorities"]
        K["Controller"]
    end
    A --> B --> C
    C -- inválido/expirado --> X["Continua sem autenticação"]
    C -- válido --> D --> F --> G --> H --> G --> F --> I
    I -- sim --> E --> J
    I -- não --> X
    X --> J
    J -->|rota pública ou regra satisfeita| K
    J -->|sem autenticação| U401["401 Unauthorized"]
    J -->|autenticado sem authority exigida| U403["403 Forbidden"]
    classDef action fill:#e8f1ff,stroke:#2563eb,color:#102a56,stroke-width:2px
    classDef check fill:#fff4d6,stroke:#d97706,color:#542b00,stroke-width:2px
    classDef err fill:#fde2e2,stroke:#b42318,color:#5c0b06,stroke-width:2px
    class A,B,D,E,F,G,H,J,K action
    class C,I check
    class X,U401,U403 err
```

`resolveToken` remove o prefixo `Bearer `. `validateToken` analisa o JWT, confere a assinatura com a chave do servidor e verifica a validade temporal. Se falhar, o filtro segue sem estabelecer autenticação.

Se a validação passar, `getAuthentication` lê o `subject`, busca o usuário novamente pelo `UserDetailsService`, verifica o estado da conta com `AccountStatusUserDetailsChecker` e cria um `UsernamePasswordAuthenticationToken` autenticado com as authorities atuais. O filtro coloca essa autenticação no `SecurityContextHolder`.

Embora o JWT inclua a claim `roles`, o `getAuthentication` mostrado não a usa para reconstruir as authorities. Ele carrega o usuário e usa `user.getAuthorities()`. Portanto, as authorities para autorização vêm do usuário carregado do banco.

## 11. Regras de acesso às rotas

A configuração enviada inclui estas regras (resumidas):

```java
.requestMatchers("/auth/signin").permitAll()
.requestMatchers(HttpMethod.POST, "/user/v1").permitAll()
.requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
.requestMatchers("/user/v1/me").authenticated()
.requestMatchers(HttpMethod.GET, "/user/v1/**")
    .hasAnyAuthority("ADMIN", "MANAGER")
.requestMatchers("/user/v1/**")
    .hasAuthority("ADMIN")
.anyRequest().authenticated()
```

O Spring avalia as regras em ordem e aplica a primeira que corresponde. As rotas públicas e específicas devem ficar antes das regras gerais. Por isso `/user/v1/me` aparece antes do padrão `/user/v1/**`.

```mermaid
flowchart TD
    A(["Chega à autorização de rota"]) --> R{"Qual regra corresponde primeiro?"}
    R -->|"POST /auth/signin"| PUB["permitAll<br/>segue sem exigir login"]
    R -->|"POST /user/v1"| PUB
    R -->|"Swagger UI ou API docs"| PUB
    R -->|"/user/v1/me"| AUTH{"Está autenticado?"}
    R -->|"GET /user/v1/**"| GETAUTH{"Tem ADMIN ou MANAGER?"}
    R -->|"Outro método em /user/v1/**"| ADMIN{"Tem ADMIN?"}
    R -->|"Qualquer outra rota"| ANY{"Está autenticado?"}
    AUTH -->|sim| OK["Acesso permitido"]
    AUTH -->|não| E401["401 Unauthorized"]
    GETAUTH -->|sim| OK
    GETAUTH -->|não| E403["403 Forbidden"]
    ADMIN -->|sim| OK
    ADMIN -->|não| E403
    ANY -->|sim| OK
    ANY -->|não| E401
    PUB --> OK
    classDef pub fill:#e9f8ef,stroke:#15803d,color:#123b24,stroke-width:2px
    classDef check fill:#fff4d6,stroke:#d97706,color:#542b00,stroke-width:2px
    classDef error fill:#fde2e2,stroke:#b42318,color:#5c0b06,stroke-width:2px
    class PUB,OK pub
    class R,AUTH,GETAUTH,ADMIN,ANY check
    class E401,E403 error
```

`Permission.getAuthority()` devolve o texto `description` vindo da permissão carregada. `hasAuthority("ADMIN")` compara esse valor exatamente com `ADMIN`; `hasAnyAuthority(...)` aceita qualquer autoridade listada.

### Status de resposta mais comuns neste fluxo

- **200 OK:** login concluído; o corpo contém `TokenDTO`.
- **400 Bad Request:** JSON ilegível ou falha em `@NotBlank` do `LoginDTO`.
- **401 Unauthorized:** login ou senha inválidos; ou chamada protegida sem autenticação JWT válida (token ausente, inválido ou expirado).
- **403 Forbidden:** usuário autenticado, mas sem authority exigida pela rota.

No login, o `CustomEntityResponseHandler_RealProject` trata `AuthenticationException` e responde com mensagem genérica para não revelar se o e-mail existe ou qual status a conta possui:

```java
@ExceptionHandler(AuthenticationException.class)
public ResponseEntity<ExceptionResponse> handleAuthenticationException(...) {
    ExceptionResponse response = new ExceptionResponse(
            new Date(),
            "Login ou senha inválidos.",
            request.getDescription(false));

    return new ResponseEntity<>(response, HttpStatus.UNAUTHORIZED);
}
```

`ExceptionResponse` organiza o corpo do erro nos campos `timestamp`, `message` e `details`. Essa classe representa a resposta; o handler é quem escolhe a mensagem e o status HTTP.

## Pontos importantes para lembrar

1. A senha em texto puro é enviada ao login por HTTPS em produção; ela não é colocada no JWT.
2. O `UsernamePasswordAuthenticationToken` de dois argumentos é o pedido com credenciais; depois de `authenticate(...)`, `Authentication` representa o resultado e contém o principal.
3. O principal é o usuário (`User`/`UserDetails`), não o JWT.
4. `permitAll()` permite chegar à rota sem token; não significa que as credenciais do login são aceitas sem validação.
5. O token contém a claim `roles`, mas no filtro fornecido as authorities são recarregadas pelo `UserDetailsService`.
6. O `AuthenticationManager` vem de `AuthenticationConfiguration`. Nas classes enviadas não há um `AuthenticationProvider` declarado explicitamente; o documento descreve a delegação do Spring sem atribuir a ela uma classe explícita do projeto.

## Resumo em uma linha

```text
POST /auth/signin → validar LoginDTO → carregar usuário → verificar status e senha BCrypt → obter principal e authorities → assinar JWT → devolver TokenDTO → cliente envia Bearer JWT nas próximas chamadas.
```