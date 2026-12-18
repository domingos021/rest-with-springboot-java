# Camada de Login com JWT e Spring Security

> Guia conceitual do projeto `restwithspringbootjava`.
> Explica **o que** é a camada de login, **por que** cada dependência existe, **como** as peças conversam e **onde** ela se separa da camada de contas de usuário (`User`).

---

## Sumário

1. [O problema que a camada resolve](#1-o-problema-que-a-camada-resolve)
2. [Conceitos que você precisa dominar](#2-conceitos-que-você-precisa-dominar)
3. [Camada de contas x camada de login (a diferença)](#3-camada-de-contas-x-camada-de-login-a-diferença)
4. [Dependências e por que cada uma existe](#4-dependências-e-por-que-cada-uma-existe)
5. [Mapa das peças](#5-mapa-das-peças)
6. [Fluxos passo a passo](#6-fluxos-passo-a-passo)
7. [Configuração](#7-configuração)
8. [SecurityConfig linha por linha](#8-securityconfig-linha-por-linha)
9. [Exemplos práticos](#9-exemplos-práticos)
10. [Segurança: o que protege e o que ainda falta](#10-segurança-o-que-protege-e-o-que-ainda-falta)
11. [Armadilhas e erros comuns](#11-armadilhas-e-erros-comuns)
12. [Próximos passos](#12-próximos-passos)
13. [Glossário](#13-glossário)

---

## 1. O problema que a camada resolve

O HTTP **não tem memória**: cada requisição chega ao servidor sem nenhuma lembrança da anterior. Sem uma camada de segurança, a API responde a qualquer pessoa que souber a URL:

```
GET /person/v2/1     ->  200 OK (para qualquer um)
PUT /user/v1/7       ->  200 OK (qualquer um altera qualquer usuário)
```

A camada de login responde a duas perguntas:

| Pergunta | Nome técnico | Quem responde |
|---|---|---|
| **Quem é você?** | Autenticação (*authentication*) | Login com usuário e senha, depois o token |
| **O que você pode fazer?** | Autorização (*authorization*) | Perfis/permissões (`ADMIN`, `COMMON_USER`...) |

Hoje o projeto resolve **a primeira** por completo e deixa a base pronta para a segunda (veja o [capítulo 12](#12-próximos-passos)).

### A ideia central em uma imagem

```
        1) "Sou o domingos, esta é minha senha"
 Cliente ------------------------------------------> API   (POST /auth/signin)
        <------------------------------------------
        2) "Confirmado. Leve este TOKEN (crachá)"

        3) "Quero o usuário 1. Aqui está meu crachá"
 Cliente ------------------------------------------> API   (GET /user/v1/1
        <------------------------------------------         Authorization: Bearer <token>)
        4) "Crachá válido. Aqui estão os dados"
```

A senha viaja **uma vez** (no login). Depois disso, o cliente só mostra o token.

---

## 2. Conceitos que você precisa dominar

### 2.1 Autenticação x Autorização

| | Autenticação | Autorização |
|---|---|---|
| Pergunta | Quem é você? | O que você pode fazer? |
| Quando acontece | Primeiro | Depois de autenticar |
| Falha devolve | **401 Unauthorized** | **403 Forbidden** |
| No projeto | `AuthService`, `JwtTokenFilter` | `@PreAuthorize`, `hasRole(...)` (próximo passo) |

> Dica de memória: o nome do 401 é "não autorizado", mas o significado real é **"não autenticado"**. O 403 é o "autenticado, porém sem permissão".

### 2.2 Sessão x Token (stateless)

| | Sessão (cookie) | Token JWT (**usado aqui**) |
|---|---|---|
| Onde fica o estado | No servidor (memória/banco) | **No próprio token**, com o cliente |
| Escala com vários servidores | Precisa compartilhar sessões | Qualquer servidor valida sozinho |
| Bom para | Sites com páginas renderizadas | APIs REST, mobile, SPA (React) |
| Revogar na hora | Fácil (apaga a sessão) | Difícil (ver [capítulo 10](#10-segurança-o-que-protege-e-o-que-ainda-falta)) |

Por isso a configuração usa `SessionCreationPolicy.STATELESS`: o servidor **não guarda** quem está logado.

### 2.3 O que é um JWT

JWT (*JSON Web Token*) é uma string com **três partes** separadas por ponto:

```
eyJhbGciOiJIUzI1NiJ9 . eyJzdWIiOiJkb21pbmdvcyIsLi4ufQ . 3xK9...assinatura...
└──── HEADER ──────┘   └────────── PAYLOAD ─────────┘   └──── SIGNATURE ────┘
```

Cada parte é JSON em Base64URL. Decodificadas:

**Header**: como foi assinado.

```json
{ "alg": "HS256" }
```

**Payload**: os dados (*claims*).

```json
{
  "sub": "domingos",
  "roles": ["COMMON_USER"],
  "iat": 1765920000,
  "exp": 1765923600
}
```

| Claim | Significado |
|---|---|
| `sub` | *subject*: de quem é o token (o login) |
| `roles` | perfis do usuário (claim nossa, informativa) |
| `iat` | *issued at*: quando foi emitido |
| `exp` | *expiration*: quando deixa de valer |

**Signature**: `HMAC-SHA256(header + "." + payload, chaveSecreta)`.

#### O ponto mais importante sobre JWT

> **O JWT é assinado, não criptografado.**

- **Assinado** significa: se alguém alterar uma letra do payload, a assinatura deixa de bater e o servidor rejeita. Só quem tem a chave secreta consegue gerar um token válido.
- **Não criptografado** significa: **qualquer pessoa pode ler o payload** (basta decodificar o Base64). Por isso **nunca** se coloca senha, CPF ou dado sensível dentro do token.

### 2.4 Hash de senha (BCrypt)

A senha **nunca** é guardada em texto puro, nem criptografada (que seria reversível). Guarda-se o **hash**: uma transformação de mão única.

```
"minhaSenha123"  --BCrypt-->  "$2a$10$N9qo8uLOickgx2ZMRZoMye..."   (impossível voltar)
```

No login, o Spring aplica o mesmo hash à senha digitada e **compara os dois hashes** (`passwordEncoder.matches(senhaDigitada, hashDoBanco)`).

O BCrypt é **lento de propósito**: isso torna caro para um atacante testar milhões de senhas.

### 2.5 Esquema Bearer

É o jeito padrão de enviar o token no cabeçalho HTTP:

```
Authorization: Bearer eyJhbGciOiJIUzI1NiJ9...
```

*Bearer* quer dizer "portador": **quem carrega o token é tratado como o dono dele**. Por isso o token precisa viajar sempre por HTTPS.

---

## 3. Camada de contas x camada de login (a diferença)

O pacote `auth` do projeto guarda **duas responsabilidades diferentes**. Confundir as duas é o erro mais comum.

### Visão rápida

| | **Camada de contas** (`User`) | **Camada de login** (segurança) |
|---|---|---|
| Pergunta que responde | **Quem existe** no sistema? | **Quem é você agora** e pode entrar? |
| Trabalha com | Entidade `User` e `Permission` no banco | Credenciais e token |
| Operações | Cadastrar, buscar, listar, atualizar | Entrar (`signin`), validar token a cada requisição |
| Endpoints | `/user/v1` | `/auth/signin` |
| Classes principais | `UserServiceV1`, `UserController`, `UserMapper_MapStruct`, `UserRepository` | `AuthService`, `AuthController`, `JwtTokenProvider`, `JwtTokenFilter`, `SecurityConfig` |
| DTOs | `UserDTO`, `UserInsertDTO`, `UserUpdateDTO` | `LoginDTO`, `TokenDTO` |
| Mexe no banco? | Sim (CRUD) | Só lê (para carregar o usuário) |
| Precisa de mapper? | Sim (DTO <-> Entity) | **Não** (não há entidade nova) |
| Analogia | O **cadastro de funcionários** do RH | A **catraca** na portaria, que lê o crachá |

### A ponte entre as duas: `UserService`

Existem **dois** services com "User" no nome, e isso é proposital:

| Classe | Implementa | Papel |
|---|---|---|
| `UserServiceV1` | nada | **Regras de negócio** do cadastro (CRUD, hash da senha, permissão inicial) |
| `UserService` | `UserDetailsService` | **Ponte com o Spring Security**: dado um login, devolve o `User` (que implementa `UserDetails`) |

Por que não juntar em uma classe só?

1. **Responsabilidade única**: um cuida do negócio, o outro só ensina o Spring a encontrar usuários.
2. **Evita dependência circular**: o `PasswordEncoder` é usado pelo cadastro e pela segurança. Se o `UserDetailsService` carregasse também o cadastro, o Spring poderia acusar `A depende de B que depende de A` na inicialização.

### Como as duas camadas se encontram

```
 CAMADA DE LOGIN                          CAMADA DE CONTAS
 ───────────────                          ────────────────
 AuthController
      │
 AuthService
      │
 AuthenticationManager ──► UserService ──► UserRepository ──► tabela users
                          (UserDetailsService)                (+ user_permission)
                                │
                                └─► devolve User (implements UserDetails)
```

A camada de login **não conhece o banco**: ela pede o usuário por meio do contrato `UserDetailsService`. Se um dia os usuários vierem de outro lugar (LDAP, serviço externo), só o `UserService` muda.

### A entidade `User` é o elo

A entidade implementa `UserDetails`, o contrato que o Spring Security entende:

| Método do contrato | Vem de | Usado para |
|---|---|---|
| `getUsername()` | `userName` | identificar o login |
| `getPassword()` | `password` (hash) | comparar com a senha digitada |
| `getAuthorities()` | lista `permissions` | saber os perfis |
| `isEnabled()`, `isAccountNonLocked()`... | colunas de status | bloquear contas |

> **Regra de segurança embutida:** status `null` conta como `false`. Um `new User()` nasce **bloqueado**; quem cadastra (o `UserServiceV1`) precisa liberar os quatro status de forma explícita.

---

## 4. Dependências e por que cada uma existe

### 4.1 Spring Security

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-security</artifactId>
</dependency>
```

**Por que:** é a base de tudo. Traz o `AuthenticationManager`, o `PasswordEncoder`, o `SecurityFilterChain`, o contrato `UserDetails` e a cadeia de filtros que intercepta **toda** requisição.

> **Efeito colateral importante:** só de adicionar esta dependência, o Spring Boot **bloqueia todas as rotas** (401) e gera uma senha aleatória no log. A `SecurityConfig` existe para substituir esse comportamento padrão pela nossa regra.

### 4.2 jjwt (três artefatos)

```xml
<dependency>
    <groupId>io.jsonwebtoken</groupId>
    <artifactId>jjwt-api</artifactId>
    <version>0.12.6</version>
</dependency>
<dependency>
    <groupId>io.jsonwebtoken</groupId>
    <artifactId>jjwt-impl</artifactId>
    <version>0.12.6</version>
    <scope>runtime</scope>
</dependency>
<dependency>
    <groupId>io.jsonwebtoken</groupId>
    <artifactId>jjwt-jackson</artifactId>
    <version>0.12.6</version>
    <scope>runtime</scope>
</dependency>
```

**Por que três?** A biblioteca separa **interface** de **implementação**:

| Artefato | Escopo | Função |
|---|---|---|
| `jjwt-api` | compile | As interfaces e classes que **o seu código usa** (`Jwts`, `Keys`, `JwtException`) |
| `jjwt-impl` | runtime | A implementação interna. Seu código **não deve** depender dela diretamente |
| `jjwt-jackson` | runtime | Converte os claims de/para JSON usando o **Jackson** (que o Spring já usa) |

O escopo `runtime` é uma proteção: o compilador impede que você use por engano classes internas que podem mudar entre versões.

**Por que jjwt e não outra?**

| Opção | Quando faz sentido |
|---|---|
| **jjwt** (usada) | Simples, didática, muito usada em cursos e projetos Spring |
| `java-jwt` (Auth0) | Alternativa equivalente, API diferente |
| `spring-boot-starter-oauth2-resource-server` | Quando há um servidor de identidade externo (Keycloak, Auth0). É mais completo e mais complexo |

### 4.3 Dependências que o projeto já tinha e a camada reaproveita

| Dependência | Papel nesta camada |
|---|---|
| `spring-boot-starter-validation` | `@Valid`, `@NotBlank` no `LoginDTO` (devolve 400 se faltar login/senha) |
| `spring-boot-starter-hateoas` | `UserDTO` estende `RepresentationModel` (links `self`/`users`) |
| `mapstruct` | Converte `User` <-> DTOs na camada de contas |
| `springdoc-openapi` | Swagger do `AuthController` e do `UserController` |
| `jackson-dataformat-xml` / YAML | Permite `Accept: application/xml` e `application/yaml` nos endpoints |
| `spring-boot-starter-data-jpa` + PostgreSQL + Flyway | Tabelas `users`, `permission`, `user_permission` |

---

## 5. Mapa das peças

### 5.1 Pacotes

```
com.dinisjovete.restwithspringbootjava
│
├── config
│   ├── hateoas/auth ........ UserHateoasAssembler
│   └── security ............ SecurityConfig
│
├── security
│   └── jwt ................. JwtTokenProvider, JwtTokenFilter
│
├── controllers/auth ........ AuthController, AuthControllerDocs,
│                             UserController, UserControllerDocs
│
├── services/auth ........... AuthService, UserService, UserServiceV1
│
├── repositories/auth ....... UserRepository, PermissionRepository
│
├── mappers/mapperstruct/auth  UserMapper_MapStruct
│
├── data/dto/auth
│   ├── user ................ UserDTO, UserInsertDTO, UserUpdateDTO
│   └── login ............... LoginDTO, TokenDTO
│
└── data_model/entities/auth  User, Permission
```

### 5.2 Responsabilidade de cada classe de login

| Classe | Responsabilidade | O que **não** faz |
|---|---|---|
| `LoginDTO` | Entrada do login (`Login`, `Senha`) com validação | Não tem `toString()`: a senha não vaza em log |
| `TokenDTO` | Resposta do login (token, datas, login) | Não carrega senha nem permissões completas |
| `AuthController` | Recebe o HTTP, valida, delega | Nenhuma regra de negócio |
| `AuthService` | Pede ao `AuthenticationManager` para autenticar e gera o token | Não compara senha (quem compara é o Spring) |
| `UserService` | Carrega o usuário por login (`UserDetailsService`) | Não cadastra nem edita |
| `JwtTokenProvider` | Cria, valida e lê tokens | Não conhece HTTP de rotas nem regras de acesso |
| `JwtTokenFilter` | A cada requisição, lê o token e autentica | Não decide quais rotas são públicas |
| `SecurityConfig` | Define rotas públicas/protegidas, stateless, 401 | Não valida token (delega ao filtro) |

### 5.3 O que o Spring faz por você (e por isso **não** escrevemos)

| Peça do Spring | O que faz |
|---|---|
| `AuthenticationManager` | Coordena a autenticação |
| `DaoAuthenticationProvider` | Busca o usuário, **compara a senha com o hash** e confere o status da conta |
| `PasswordEncoder` (BCrypt) | Gera e compara hashes |
| `SecurityContextHolder` | Guarda "quem é o usuário desta requisição" |
| `AccountStatusUserDetailsChecker` | Lança erro se a conta está bloqueada/desabilitada/expirada |

---

## 6. Fluxos passo a passo

### 6.1 Cadastro: `POST /user/v1` (camada de contas)

```
Cliente  ──►  { "Login":"domingos", "Nome_completo":"...", "Senha":"minhaSenha123" }

UserController      @Valid valida tamanho/padrão do login e da senha (8 a 72)
      │
UserServiceV1.create
      ├─ existsByUserName?  sim ──► 409 Conflict
      ├─ mapper: UserInsertDTO ──► User
      ├─ senha ──► passwordEncoder.encode(...)   (vira hash)
      ├─ 4 status ──► true   (conta liberada)
      ├─ permissão inicial ──► buscada no banco (o cliente NÃO escolhe)
      └─ save
      │
Cliente  ◄──  201 Created + UserDTO (sem senha)
```

> A senha tem **máximo de 72 caracteres** porque o BCrypt só lê os primeiros 72 bytes. Sem esse limite, o restante seria ignorado em silêncio.

### 6.2 Login: `POST /auth/signin`

```
 1. Cliente envia { "Login": "...", "Senha": "..." }
 2. JwtTokenFilter roda, não acha token, segue (a rota é pública)
 3. AuthController valida (@Valid) e chama AuthService.signIn
 4. AuthService entrega ao AuthenticationManager
 5. DaoAuthenticationProvider chama UserService.loadUserByUsername(login)
 6. UserService consulta UserRepository.findByUserName ──► User
 7. Provider compara: passwordEncoder.matches(senhaDigitada, hashDoBanco)
 8. Provider confere: enabled, não bloqueada, não expirada
 9. Deu certo ──► AuthService monta a lista de roles
10. JwtTokenProvider.createAccessToken(login, roles) ──► TokenDTO
11. Cliente recebe 200 + token
```

**Se algo falhar** (login inexistente, senha errada, conta bloqueada): o Spring lança uma `AuthenticationException`, o `ControllerAdvice` captura e responde **401** com a mensagem genérica *"Login ou senha inválidos."*

> A mensagem é **igual** para login inexistente e senha errada. Se fossem diferentes, um atacante descobriria quais logins existem (*user enumeration*).

### 6.3 Requisição protegida: `GET /user/v1/1`

```
 1. Cliente envia  Authorization: Bearer <token>
 2. JwtTokenFilter:
      a) resolveToken      ──► extrai o texto depois de "Bearer "
      b) validateToken     ──► confere assinatura E validade (exp)
      c) getAuthentication ──► lê o "sub", RECARREGA o usuário no banco,
                               confere o status da conta
      d) coloca o resultado no SecurityContext ("esta requisição é do domingos")
 3. authorizeHttpRequests: a rota exige authenticated()? Há autenticação? Sim ──► segue
 4. UserController.findById executa normalmente
```

| Situação | Resultado |
|---|---|
| Sem cabeçalho `Authorization` | **401** |
| Token com assinatura alterada | **401** |
| Token expirado | **401** |
| Usuário apagado/bloqueado depois do login | **401** (o filtro recarrega do banco) |
| Token válido | **200** |

> **Por que recarregar o usuário a cada requisição?** Custa uma consulta, mas garante que bloquear uma conta tem efeito **imediato**, mesmo que o token dela ainda esteja dentro da validade. É um bom ponto de equilíbrio para o projeto.

---

## 7. Configuração

### 7.1 `application.properties`

```properties
# Chave do HS256: mínimo de 32 caracteres. Em produção, venha da variável de ambiente.
security.jwt.secret=${JWT_SECRET:troque-esta-chave-por-uma-com-pelo-menos-32-caracteres}

# Validade do token em milissegundos (3600000 = 1 hora)
security.jwt.expire-length=3600000
```

### 7.2 Sobre a chave secreta

| Regra | Motivo |
|---|---|
| Mínimo 32 caracteres (256 bits) | O HS256 exige. Menos que isso lança `WeakKeyException` na subida |
| Nunca no Git | Quem tem a chave **fabrica tokens válidos de qualquer usuário** (inclusive admin) |
| Vir de variável de ambiente (`JWT_SECRET`) | Mesmo padrão que você já usa para `MAIL_USER`, `CORS_ORIGINS` etc. |
| Trocar a chave invalida todos os tokens | Útil em caso de vazamento: todo mundo precisa logar de novo |

> O tamanho da chave também escolhe o algoritmo: 32 bytes = HS256, 48 = HS384, 64 = HS512.

### 7.3 Tempo de expiração

| Valor | Trade-off |
|---|---|
| Curto (15 min a 1 h) | Mais seguro: token roubado vale pouco. O usuário precisa logar mais vezes |
| Longo (dias) | Confortável, mas um token vazado fica perigoso por muito tempo |

A solução de mercado para ter os dois é o **refresh token** (ver [capítulo 12](#12-próximos-passos)).

---

## 8. SecurityConfig linha por linha

```java
http
    .httpBasic(AbstractHttpConfigurer::disable)
    .formLogin(AbstractHttpConfigurer::disable)
    .csrf(AbstractHttpConfigurer::disable)
    .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
    .exceptionHandling(h -> h.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
    .authorizeHttpRequests(auth -> auth
        .requestMatchers("/auth/signin").permitAll()
        .requestMatchers(HttpMethod.POST, "/user/v1").permitAll()
        .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
        .anyRequest().authenticated())
    .addFilterBefore(new JwtTokenFilter(tokenProvider), UsernamePasswordAuthenticationFilter.class)
    .build();
```

| Linha | O que faz | Por que |
|---|---|---|
| `httpBasic` disable | Desliga o login por popup do navegador | Usamos token, não Basic Auth |
| `formLogin` disable | Desliga a página de login HTML do Spring | É uma API, não um site |
| `csrf` disable | Desliga a proteção CSRF | CSRF ataca **cookies de sessão**. Com token no cabeçalho e sem sessão, o navegador não envia credencial sozinho |
| `STATELESS` | Servidor não cria nem usa sessão | O estado está no token |
| `authenticationEntryPoint(401)` | Falta de credencial devolve **401** | O padrão do Spring, sem form/basic, devolveria **403** |
| `permitAll` em `/auth/signin` | Login é público | Ninguém tem token antes de logar |
| `permitAll` em `POST /user/v1` | Cadastro é público | Ninguém tem token antes de se cadastrar |
| `permitAll` no Swagger | Documentação acessível | Útil em desenvolvimento (restrinja em produção) |
| `anyRequest().authenticated()` | **Todo o resto exige token** | Padrão seguro: o que não foi liberado está bloqueado |
| `addFilterBefore(...)` | Põe o `JwtTokenFilter` antes do filtro de login por formulário | O token precisa ser lido antes de o Spring decidir se há autenticação |

### Por que o filtro NÃO é `@Component`

Se `JwtTokenFilter` fosse um bean, o Spring Boot o registraria **automaticamente como filtro de servlet**, além de ele estar na cadeia do Spring Security. Resultado: roda **duas vezes** por requisição. Por isso a `SecurityConfig` o instancia com `new JwtTokenFilter(tokenProvider)`.

### Regra de ouro das rotas

> Liste o que é **público** e deixe todo o resto protegido (`anyRequest().authenticated()`). O contrário (listar o que é protegido) faz com que uma rota nova esqueça de ser protegida.

---

## 9. Exemplos práticos

### 9.1 Passo 1: cadastrar

```http
POST http://localhost:8080/user/v1
Content-Type: application/json

{
  "Login": "domingos",
  "Nome_completo": "Domingos Jovete",
  "Senha": "minhaSenha123"
}
```

Resposta `201 Created`:

```json
{
  "ID_usuário": 1,
  "Login": "domingos",
  "Nome_completo": "Domingos Jovete",
  "Habilitado": true,
  "Perfis": ["COMMON_USER"],
  "_links": {
    "self":  { "href": "http://localhost:8080/user/v1/1" },
    "users": { "href": "http://localhost:8080/user/v1" }
  }
}
```

Repare: a **senha não volta** (não existe no `UserDTO`) e o cliente **não escolheu** o perfil.

### 9.2 Passo 2: login

```http
POST http://localhost:8080/auth/signin
Content-Type: application/json

{
  "Login": "domingos",
  "Senha": "minhaSenha123"
}
```

Resposta `200 OK`:

```json
{
  "Login": "domingos",
  "Autenticado": true,
  "Criado_em": "2026-12-16T21:00:00Z",
  "Expira_em": "2026-12-16T22:00:00Z",
  "Token_de_acesso": "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJkb21pbmdvcyIs...."
}
```

### 9.3 Passo 3: usar o token

```http
GET http://localhost:8080/user/v1/1
Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJkb21pbmdvcyIs....
```

Com `curl`:

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/auth/signin \
  -H "Content-Type: application/json" \
  -d '{"Login":"domingos","Senha":"minhaSenha123"}' | jq -r '.Token_de_acesso')

curl http://localhost:8080/user/v1/1 -H "Authorization: Bearer $TOKEN"
```

No **Postman**: aba *Authorization* -> tipo *Bearer Token* -> cole o token. Ele monta o cabeçalho para você.

### 9.4 Respostas de erro

| Requisição | Status | Motivo |
|---|---|---|
| `POST /auth/signin` sem `Senha` | **400** | `@NotBlank` do `LoginDTO` |
| `POST /auth/signin` com senha errada | **401** | `BadCredentialsException` -> *"Login ou senha inválidos."* |
| `POST /auth/signin` com login inexistente | **401** | Mesma mensagem (não revela se o login existe) |
| `POST /user/v1` com login já usado | **409** | `ResourceConflictException` |
| `POST /user/v1` com senha de 5 caracteres | **400** | `@Size(min = 8)` |
| `GET /user/v1/1` sem token | **401** | Entry point do Spring Security |
| `GET /user/v1/1` com token adulterado | **401** | Assinatura não bate |
| `GET /user/v1/1` com token expirado | **401** | `exp` no passado |
| `GET /user/v1/999` com token válido | **404** | `ResourceNotFoundException` |

### 9.5 Inspecionando um token

Em desenvolvimento, você pode decodificar o payload localmente:

```bash
echo "<parte-do-meio-do-token>" | base64 -d
# {"sub":"domingos","roles":["COMMON_USER"],"iat":1765920000,"exp":1765923600}
```

> Evite colar **tokens reais** em sites de terceiros (como jwt.io). Um token válido é uma credencial.

### 9.6 Exemplo de teste de segurança (conceito)

O que cada tipo de teste precisa lembrar agora que a API é protegida:

```java
// 1) Faça login uma vez e reutilize o token nos outros testes
String token = given()
        .contentType(ContentType.JSON)
        .body(Map.of("Login", "domingos", "Senha", "minhaSenha123"))
    .when().post("/auth/signin")
    .then().statusCode(200)
    .extract().path("Token_de_acesso");

// 2) Envie o token em cada requisição protegida
given()
        .header("Authorization", "Bearer " + token)
    .when().get("/person/v2/1")
    .then().statusCode(200);

// 3) Confirme que sem token a resposta é 401
given()
    .when().get("/person/v2/1")
    .then().statusCode(401);
```

---

## 10. Segurança: o que protege e o que ainda falta

### 10.1 O que já está protegido

| Ameaça | Defesa |
|---|---|
| Vazamento do banco expor senhas | Senhas guardadas só como **hash BCrypt** |
| Senha vazando na resposta da API | `UserDTO` **não tem** campo de senha |
| Senha vazando em log | `LoginDTO` e `UserInsertDTO` sem `toString()`; entidade `User` sem senha no `toString()` |
| Alguém forjar um token | Assinatura HS256 com chave secreta |
| Token roubado valer para sempre | Expiração (`exp`) |
| Descobrir quais logins existem | Mesma mensagem de erro para login e senha inválidos |
| Cliente se cadastrar como ADMIN | O DTO não aceita perfil; o service atribui o inicial |
| Cliente liberar a própria conta | O DTO não aceita os status; o service define |
| Conta bloqueada continuar acessando | O filtro recarrega o usuário e confere o status |
| Esquecer de proteger uma rota nova | `anyRequest().authenticated()` |

### 10.2 O que ainda **não** está protegido (conhecer é parte do trabalho)

| Lacuna | Risco | Caminho |
|---|---|---|
| **Qualquer usuário logado** altera ou lista **qualquer** conta (`PUT /user/v1/{id}`, `GET /user/v1`) | Falta de autorização (já há autenticação) | `@PreAuthorize` por perfil ou por dono da conta |
| Não há **logout** real | O token vale até expirar | Lista de tokens revogados ou refresh token |
| Sem **limite de tentativas** de login | Força bruta de senhas | *Rate limit* (ex.: Bucket4j) ou bloqueio após N falhas |
| Sem **HTTPS** | O token e a senha podem ser lidos na rede (*Bearer*) | TLS no proxy/servidor em produção |
| Swagger público | Expõe o mapa da API | Restringir fora de desenvolvimento |
| Troca de senha inexistente | Usuário não consegue trocar | Fluxo próprio (`ChangePasswordDTO`), exigindo a senha atual |

---

## 11. Armadilhas e erros comuns

| Sintoma | Causa provável | Solução |
|---|---|---|
| **Todas as rotas viraram 401** depois de adicionar o Security | Comportamento esperado: agora tudo exige token | Logar e enviar o `Bearer`; atualizar os testes |
| **403** em vez de 401 sem token | Faltou o `authenticationEntryPoint(HttpStatusEntryPoint(UNAUTHORIZED))` | Configurar o entry point |
| `WeakKeyException` na subida | Chave com menos de 32 caracteres | Usar chave de 32+ caracteres |
| Login sempre dá 401 com senha certa | Hash no banco não é do mesmo `PasswordEncoder` (ex.: senha em texto puro inserida por migration) | Gerar o hash com o mesmo encoder do cadastro |
| Login dá 401 mesmo com cadastro recém-feito | Status da conta `null`/`false` | O service precisa definir os 4 status como `true` |
| `ClassCastException` em `getAuthorities` / erro de compilação | `Permission` não implementa `GrantedAuthority` | Implementar `getAuthority()` devolvendo a descrição |
| Filtro executa **duas vezes** | `JwtTokenFilter` virou `@Component` | Remover a anotação e instanciar na `SecurityConfig` |
| `BeanCurrentlyInCreationException` (dependência circular) | `UserDetailsService` dependendo do cadastro/encoder | Manter `UserService` e `UserServiceV1` separados |
| `AccessDeniedException` virando **500** | `@ExceptionHandler(Exception.class)` no `ControllerAdvice` engole a exceção | Criar handler específico para `AccessDeniedException` devolvendo **403** |
| Exceção do **filtro** não aparece no `ControllerAdvice` | O `ControllerAdvice` só vê erros **dentro** do MVC; o filtro roda antes dele | Por isso o filtro não lança exceção: apenas deixa de autenticar e o Spring responde 401 |
| Token "novo" some depois de reiniciar | Chave gerada aleatoriamente a cada subida | Usar chave **fixa** vinda do ambiente |

---

## 12. Próximos passos

1. **Autorização por perfil**: usar `@PreAuthorize("hasAuthority('ADMIN')")` (a `@EnableMethodSecurity` já está ligada) e restringir `GET /user/v1` a administradores e `PUT /user/v1/{id}` ao próprio dono ou admin.
2. **Handler para 403**: tratar `AccessDeniedException` no `ControllerAdvice`.
3. **Refresh token**: access token curto (15 min) + refresh token longo, para renovar sem pedir a senha de novo.
4. **Trocar senha**: `ChangePasswordDTO` com a senha atual obrigatória.
5. **Limite de tentativas** de login.
6. **Testes**: `@WebMvcTest` do `AuthController` (com `@MockitoBean` no `AuthService`) e testes de integração com RestAssured enviando o token.
7. **Revisar o Swagger**: botão *Authorize* com esquema Bearer, para testar as rotas protegidas pela interface.

---

## 13. Glossário

| Termo | Significado |
|---|---|
| **Autenticação** | Provar quem você é |
| **Autorização** | Definir o que você pode fazer |
| **Stateless** | O servidor não guarda estado entre requisições |
| **JWT** | *JSON Web Token*: token assinado com três partes (header.payload.signature) |
| **Claim** | Informação dentro do payload (`sub`, `exp`, `roles`...) |
| **Bearer** | Esquema do cabeçalho `Authorization` onde o portador do token é o dono dele |
| **Hash** | Transformação de mão única, usada para guardar senhas |
| **BCrypt** | Algoritmo de hash lento de propósito, próprio para senhas |
| **HS256** | HMAC com SHA-256: assinatura simétrica (a mesma chave assina e valida) |
| **UserDetails** | Contrato do Spring Security que representa o usuário |
| **UserDetailsService** | Contrato que ensina o Spring a buscar um usuário pelo login |
| **GrantedAuthority** | Uma permissão/perfil de um usuário no Spring Security |
| **AuthenticationManager** | Componente que executa a autenticação |
| **SecurityFilterChain** | A cadeia de filtros e regras de segurança da aplicação |
| **SecurityContext** | Local onde o Spring guarda quem é o usuário da requisição atual |
| **Entry point** | Componente que decide a resposta quando falta autenticação |
| **CSRF** | Ataque que explora cookies de sessão enviados automaticamente pelo navegador |
| **User enumeration** | Descobrir quais logins existem a partir das mensagens de erro |
| **Refresh token** | Token de longa duração usado apenas para pedir um novo access token |