# Refresh Token

Conceito, uso e implementação com Spring Boot.

> **Sobre os exemplos:** os trechos da seção 6 vêm do `RefreshTokenService` do projeto. Os marcados como **exemplo ilustrativo** (configuração, migration e repositório) precisam ser conferidos com o código real.

## 1. O que é

O refresh token é uma credencial de vida longa que serve para **obter um novo access token sem pedir a senha de novo**. Ele não dá acesso aos recursos da API: é enviado somente ao endpoint de renovação.

| | Access token | Refresh token |
|---|---|---|
| Para que serve | Acessar os recursos da API | Obter novos tokens |
| Validade típica | Minutos | Dias ou semanas |
| Enviado em | Toda requisição protegida | Apenas na renovação |
| Formato neste projeto | JWT | Valor aleatório (opaco) |
| Guardado no servidor | Normalmente não | Sim, somente o hash |
| Revogação | Difícil antes de expirar | Imediata, pelo banco |

### 1.1 Access token

É o "crachá" de cada requisição. Neste projeto é um JWT: carrega informações (claims), como o usuário e a expiração, e é assinado. O servidor valida a assinatura e a expiração, em geral sem consultar o banco.

```http
GET /recurso-protegido HTTP/1.1
Authorization: Bearer <access-token>
```

A assinatura impede alterações, mas **não esconde o conteúdo**: quem tiver o JWT consegue ler os claims. Por isso, não coloque senhas ou dados sensíveis nele.

### 1.2 Refresh token

É a "chave para pedir um crachá novo". Neste projeto é um texto aleatório, sem nenhuma informação dentro. O servidor só sabe de quem ele é procurando o hash no banco.

### 1.3 JWT x token opaco

| | JWT | Token opaco |
|---|---|---|
| Contém dados | Sim, legíveis | Não |
| Validação | Assinatura e expiração | Consulta no banco |
| Vantagem | Rápido, dispensa consulta | Fácil de revogar |
| Desvantagem | Difícil de revogar antes de expirar | Exige banco a cada uso |

A combinação aproveita o melhor de cada um: o JWT é usado o tempo todo, sem consulta ao banco para validá-lo, e o token opaco é usado raramente, com controle total do servidor.

### 1.4 Se um deles vazar

- **Access token:** o invasor acessa a API até ele expirar.
- **Refresh token:** o invasor pode gerar novos access tokens, por isso é o mais sensível. A rotação permite detectar o reuso quando um token já trocado é apresentado de novo. Até isso acontecer, o invasor pode continuar com o acesso.

## 2. Qual problema resolve

Um access token curto é mais seguro, porque um token roubado vale por pouco tempo. Porém, sem refresh token, o usuário teria que fazer login a cada expiração. A dupla resolve os dois lados: **segurança** (access token curto) e **comodidade** (sessão longa e revogável).

## 3. Quando usar

**Use quando:**
- o usuário precisa continuar logado por muito tempo (web, mobile, desktop);
- o access token tem validade curta;
- é preciso encerrar sessões pelo servidor.

**Não é necessário quando:**
- a comunicação é entre servidores, que podem autenticar de novo com as próprias credenciais;
- o acesso é pontual e termina antes de o access token expirar;
- a aplicação já usa sessão no servidor com cookie.

## 4. Fluxo

```text
Cliente                              Servidor
   |--- login (usuário e senha) -------->|  cria uma família nova
   |<-- access token + refresh token ----|
   |--- requisição + access token ------>|
   |<-- 200 OK --------------------------|
   |          (access token expira)      |
   |--- requisição + access token ------>|
   |<-- 401 Unauthorized ----------------|
   |--- renovação + refresh token ------>|  revoga o antigo e cria outro
   |<-- novo access + novo refresh ------|
```

## 5. Rotação, famílias e reuso

- **Rotação:** cada refresh token é usado uma única vez. Ao renovar, ele é revogado e outro é emitido.
- **Família:** todos os tokens originados do mesmo login têm o mesmo `familyId`.
- **Detecção de reuso:** se um token já revogado reaparece, alguém pode ter copiado o token. A família inteira é revogada.

Exemplo:

1. O login gera o token **A**.
2. O usuário renova: **A** é revogado e nasce **B**.
3. Um invasor, que copiou **A**, tenta usá-lo.
4. O servidor percebe o reuso e revoga a família, inclusive **B**.
5. O usuário e o invasor precisam fazer login de novo.

Outros logins do mesmo usuário, em outros dispositivos, continuam válidos, pois são outras famílias.

## 6. Implementação no projeto

### 6.1 Geração

```java
private String generateToken() {
    byte[] bytes = new byte[32];
    secureRandom.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
}
```

São 256 bits aleatórios gerados com `SecureRandom`, resultando em 43 caracteres.

### 6.2 Armazenamento

```java
private String hash(String token) {
    try {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] result = digest.digest(token.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(result);
    } catch (NoSuchAlgorithmException e) {
        throw new IllegalStateException("SHA-256 indisponível", e);
    }
}
```

O banco guarda só o hash. O BCrypt não serve aqui, porque gera um resultado diferente a cada vez e impediria a busca. O SHA-256 é suficiente porque o token é longo e aleatório.

### 6.3 Emissão

```java
@Transactional
public Issued create(User user) {
    return issue(user, UUID.randomUUID(), Instant.now());
}

private Issued issue(User user, UUID familyId, Instant now) {
    String token = generateToken();
    Instant expiresAt = now.plusMillis(validityInMilliseconds);

    repository.save(new RefreshToken(user, hash(token), familyId, expiresAt));

    return new Issued(user, token, expiresAt);
}
```

### 6.4 Renovação

```java
@Transactional(noRollbackFor = BadCredentialsException.class)
public Issued rotate(String token) {
    Instant now = Instant.now();

    RefreshToken current = repository.findByTokenHash(hash(token))
            .orElseThrow(() -> new BadCredentialsException("Refresh token inválido!"));

    if (current.getRevokedAt() != null) {
        repository.revokeFamily(current.getFamilyId(), now);
        throw new BadCredentialsException("Refresh token inválido!");
    }

    if (!current.getExpiresAt().isAfter(now)) {
        throw new BadCredentialsException("Refresh token inválido!");
    }

    User user = current.getUser();
    new AccountStatusUserDetailsChecker().check(user);

    current.setRevokedAt(now);

    return issue(user, current.getFamilyId(), now);
}
```

Pontos importantes:

- `noRollbackFor` impede que a exceção desfaça a revogação da família.
- `setRevokedAt` é gravado pelo Hibernate no fim da transação.
- O `AccountStatusUserDetailsChecker` barra contas bloqueadas, desabilitadas ou expiradas. Ele lança `AccountStatusException`, que o tratamento de erros também deve converter em resposta de não autorizado.

## 7. Configuração

A validade é lida da propriedade `security.jwt.refresh-expire-length`, em milissegundos.

**Exemplo ilustrativo** (`application.yml`, 7 dias):

```yaml
security:
  jwt:
    refresh-expire-length: 604800000
```

| Duração | Milissegundos |
|---|---|
| 1 dia | 86400000 |
| 7 dias | 604800000 |
| 30 dias | 2592000000 |

## 8. Banco de dados

**Exemplo ilustrativo** de migration Flyway para PostgreSQL. Os nomes e o tipo de `user_id` devem seguir a entidade e a tabela de usuários reais.

```sql
CREATE TABLE refresh_tokens (
    id          BIGSERIAL    PRIMARY KEY,
    user_id     BIGINT       NOT NULL REFERENCES users (id),
    token_hash  VARCHAR(64)  NOT NULL UNIQUE,
    family_id   UUID         NOT NULL,
    expires_at  TIMESTAMPTZ  NOT NULL,
    revoked_at  TIMESTAMPTZ
);

CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (family_id);
```

## 9. Repositório

**Exemplo ilustrativo:**

```java
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    // Bloqueia a linha para que duas renovações simultâneas não passem juntas.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    // Revoga todos os tokens ainda ativos da família.
    @Modifying
    @Query("""
            update RefreshToken t
               set t.revokedAt = :now
             where t.familyId = :familyId
               and t.revokedAt is null
            """)
    void revokeFamily(@Param("familyId") UUID familyId, @Param("now") Instant now);
}
```

Com o bloqueio, a segunda requisição simultânea encontra o token já revogado e derruba a família. Por isso o cliente deve fazer **apenas uma renovação por vez**.

## 10. Exemplo de uso

Requisição de renovação no projeto, sem Authorization:

```http
POST http://localhost:8080/auth/refresh
Content-Type: application/json

{
  "Refresh_token": "{{admin_refresh_token}}"
}
```

A resposta traz o novo access token (`Token_de_acesso`) e o novo refresh token (`Refresh_token`).

Passo a passo:

1. Fazer o login uma vez. Os dois tokens são guardados.
2. Usar as rotas protegidas com o access token.
3. Quando o access token expirar, chamar `/auth/refresh`, sem informar e-mail e senha.
4. Repetir a requisição que havia sido recusada, agora com o token novo.

Isso funciona enquanto o refresh token estiver válido: não expirado, não usado e não revogado, com a conta ativa.

## 11. Authorization: Bearer Token

Na aba **Authorization** do Postman, o tipo **Bearer Token** com o valor `{{admin_token}}` envia este cabeçalho:

```http
Authorization: Bearer <access-token>
```

"Bearer" significa "portador": quem apresenta o token é tratado como o dono dele. Por isso ele deve ser protegido.

O token permite ao servidor responder duas perguntas:

| Etapa | Pergunta | Se falhar |
|---|---|---|
| **Autenticação** | Quem está fazendo a requisição? O token é válido? | 401 Unauthorized |
| **Autorização** | Esse usuário pode acessar esta rota específica? | 403 Forbidden |

Primeiro o servidor identifica o usuário pelo token e depois verifica se as permissões dele liberam a rota. Estar autenticado não significa estar autorizado: um usuário comum pode estar logado e, mesmo assim, não acessar uma rota de administrador.

> Os códigos acima são a convenção HTTP. O Spring Security pode responder 403 também para quem não está autenticado, conforme a configuração.

**No login e no refresh não se usa Bearer** (escolha "No Auth"). No login, o usuário se identifica com e-mail e senha. No refresh, com o próprio refresh token no body. As duas rotas precisam estar liberadas com `permitAll()` no `SecurityConfig`.

## 12. Scripts do Postman

Os scripts ficam em **Scripts > Post-response** e rodam depois que a resposta chega. Eles copiam os tokens para o environment, evitando copiar e colar à mão.

### 12.1 No login

```javascript
const body = pm.response.json();
const token = Object.values(body).find(v => typeof v === "string" && v.split(".").length === 3);

// Só salva se o login der certo, para um erro não apagar os tokens guardados.
if (pm.response.code === 200) {
    pm.environment.set("admin_token", token);
    pm.environment.set("admin_refresh_token", body.Refresh_token);
}
```

- `pm.response.json()` transforma a resposta em um objeto.
- `Object.values(body).find(...)` procura o access token: o primeiro texto com três partes separadas por ponto, que é o formato de um JWT (cabeçalho, conteúdo e assinatura).
- `body.Refresh_token` pega o refresh token pelo nome do campo. Ele não tem o formato de JWT.
- `pm.response.code === 200` garante que só uma resposta de sucesso substitui os valores.
- `pm.environment.set(nome, valor)` cria ou atualiza a variável no environment selecionado.

### 12.2 No refresh

```javascript
if (pm.response.code === 200) {
    const body = pm.response.json();
    pm.environment.set("admin_token", body.Token_de_acesso);
    pm.environment.set("admin_refresh_token", body.Refresh_token);
}
```

Aqui o access token é lido direto pelo nome, `body.Token_de_acesso`. É mais simples e claro. Se o login devolver o mesmo campo, este script serve para as duas requisições.

O script é **indispensável no refresh**: o token antigo é revogado a cada renovação. Se o novo não for salvo, a próxima tentativa envia o antigo, e a família inteira é revogada.

### 12.3 Como as variáveis são usadas

| Variável | Preenchida por | Usada em |
|---|---|---|
| `admin_token` | login e refresh | Authorization (Bearer) das rotas protegidas |
| `admin_refresh_token` | login e refresh | body do `/auth/refresh` |

A sintaxe `{{nome}}` é substituída pelo valor da variável no momento do envio. É preciso ter um environment selecionado no Postman.

## 13. Renovação no front-end

### 13.1 Quando cada token expira

| Situação | O que o front-end faz | Pede e-mail e senha? |
|---|---|---|
| Access token expirou, refresh válido | Chama `/auth/refresh` sozinho e repete a requisição | Não |
| Refresh token expirou ou foi revogado | Apaga os tokens e abre a tela de login | **Sim** |

Depois que o refresh token expira, não há como renovar sem login, e isso é proposital. Como cada renovação dá um novo prazo completo, quem usa o sistema com frequência continua logado. Para aumentar o tempo permitido sem uso, aumente o `refresh-expire-length`.

### 13.2 Exemplo de código

**Exemplo ilustrativo** em JavaScript. O back-end precisa responder 401 quando o access token expirar.

```javascript
const API = "http://localhost:8080";

// Guardados em memória apenas para simplificar: ao recarregar a página, se perdem.
let accessToken = null;
let refreshToken = null;
let renovacaoEmAndamento = null;

// Chame também depois do login.
function salvarTokens(novoAccess, novoRefresh) {
  accessToken = novoAccess;
  refreshToken = novoRefresh;
}

function sair() {
  salvarTokens(null, null);
  window.location.href = "/login";
}

async function renovar() {
  const res = await fetch(`${API}/auth/refresh`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ Refresh_token: refreshToken })
  });

  if (res.status === 401 || res.status === 403) {
    sair(); // refresh expirado ou inválido
    return false;
  }

  if (!res.ok) return false; // erro temporário do servidor: não desloga

  const body = await res.json();
  salvarTokens(body.Token_de_acesso, body.Refresh_token);
  return true;
}

// Várias requisições que falham juntas esperam a mesma renovação.
function renovarUmaVez() {
  if (!renovacaoEmAndamento) {
    renovacaoEmAndamento = renovar().finally(() => (renovacaoEmAndamento = null));
  }
  return renovacaoEmAndamento;
}

// Use no lugar do fetch nas rotas protegidas.
async function apiFetch(caminho, options = {}) {
  const enviar = () =>
    fetch(`${API}${caminho}`, {
      ...options,
      headers: { ...options.headers, Authorization: `Bearer ${accessToken}` }
    });

  const tokenUsado = accessToken;
  const res = await enviar();
  if (res.status !== 401) return res;

  // Se outra requisição já renovou o token, basta repetir.
  if (tokenUsado !== accessToken) return enviar();

  return (await renovarUmaVez()) ? enviar() : res;
}
```

### 13.3 Cuidados

- Em produção, prefira entregar o refresh token em um cookie `HttpOnly`, o que exige ajuste no back-end.
- O controle de renovação única vale para uma aba. Várias abas compartilhando o mesmo token precisam de coordenação entre elas.

## 14. Boas práticas

- Trafegar tokens somente por HTTPS.
- Na web, preferir cookie `HttpOnly`, `Secure` e `SameSite`, e evitar `localStorage`.
- No mobile, usar o armazenamento seguro do sistema (Keychain ou Keystore).
- Nunca registrar tokens em logs.
- Usar a mesma mensagem de erro para token inexistente, revogado ou expirado.
- No logout, revogar a família no servidor, e não apenas apagar o token no cliente.
- Ao trocar a senha, revogar todas as famílias do usuário.
- Remover periodicamente os tokens expirados.

## 15. Referências

- RFC 6749: The OAuth 2.0 Authorization Framework
- RFC 9700: Best Current Practice for OAuth 2.0 Security