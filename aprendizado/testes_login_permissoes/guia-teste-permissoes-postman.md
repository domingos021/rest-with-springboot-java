# Guia de teste de permissões no Postman

Objetivo: conferir quem pode acessar o quê nas rotas de `/user/v1`.

A API é **stateless**: ela não guarda sessão. Logar só entrega o token, e **cada requisição seguinte** precisa mandá-lo no cabeçalho `Authorization: Bearer <token>`.

- Sem token em rota protegida: **401**.
- Com o token de um usuário sem a permissão exigida: **403**.

---

## Passo 1: Preparar os usuários

Crie dois usuários com `POST /user/v1` (rota pública). Os dois nascem `COMMON_USER`. E-mail e CPF precisam ser únicos, e o CPF precisa ser válido (ou omitido, pois é opcional).

Exemplo de corpo para testes gerais:

## Usuário ADMIN

**Cadastro**

```json
{
  "Email": "domingosjoveteadmin@gmail.com",
  "Nome_completo": "Domingos Jovete",
  "CPF": "706.044.081-02",
  "Senha": "minhaSenha123"
}
```

**Login**

```json
{
  "Email": "domingosjoveteadmin@gmail.com",
  "Senha": "minhaSenha123"
}
```

## Usuário comum

**Cadastro**

```json
{
  "Email": "domingosjovetecomum@gmail.com",
  "Nome_completo": "Domingos Jovete Comum",
  "CPF": "529.982.247-25",
  "Senha": "minhaSenha123"
}
```

**Login**

```json
{
  "Email": "domingosjovetecomum@gmail.com",
  "Senha": "minhaSenha123"
}
```

**Observação:** a permissão `ADMIN` ou `COMMON_USER` é atribuída separadamente no sistema; ela não está incluída nesses JSONs.

Apaga todos os usuários e mantém as tabelas e as permissões:
```sql
BEGIN;
DELETE FROM user_permission;
DELETE FROM users;  -- troque pelo nome da sua tabela
COMMIT;

---pesquisar 
SELECT * FROM users;
SELECT * FROM user_permission;
```

Verificar as permissões e seus respectivos ids:

```sql
SELECT id, description
FROM permission
ORDER BY id;
```

- ID 1 — ADMIN
- ID 2 — MANAGER
- ID 3 — COMMON_USER

Promova um deles direto no banco, pois não existe rota para isso. Primeiro veja os ids:

```sql
SELECT u.id, u.email, p.id AS id_permission, p.description
FROM users u
JOIN user_permission up ON up.id_user = u.id
JOIN permission p ON p.id = up.id_permission
ORDER BY u.id;
```

Depois troque a permissão (substitua os números pelos reais do `SELECT`, sem os sinais `< >`):

```sql
UPDATE user_permission
SET id_permission = 1      -- id do ADMIN
WHERE id_user = 5          -- id do usuário
  AND id_permission = 3;   -- id do COMMON_USER
```

O banco responde `UPDATE 1` quando a troca funciona. Não precisa gerar o token de novo: o `JwtTokenProvider` recarrega as permissões do banco a cada requisição.

---

## Passo 2: Criar o Environment no Postman

1. Crie um Environment chamado `local`.
2. Adicione duas variáveis, com valores vazios: `admin_token` e `comum_token`.
3. Salve e **selecione** o ambiente no canto superior direito.

Sem o ambiente selecionado, o script do login não grava o token em lugar nenhum.

---

## Passo 3: Guardar o token automaticamente no login

Request `POST http://localhost:8080/auth/signin`, corpo JSON (rota pública):

```json
{
  "Email": "admin@exemplo.com",
  "Senha": "Senha@12345"
}
```

Na aba **Scripts**, em **After response** (o antigo "Tests"), cole:

```javascript
const body = pm.response.json();
const token = Object.values(body).find(v => typeof v === "string" && v.split(".").length === 3);
pm.environment.set("admin_token", token);
```

Pontos de atenção:

- **Before request** deve ficar **vazio**. Nessa fase ainda não existe resposta, e `pm.response.json()` dá `TypeError: Cannot read properties of undefined (reading 'json')`.
- Scripts também existem na **coleção** e nas **pastas**, e rodam em todos os requests dentro delas. Se o erro persistir, procure lá.

Para o usuário comum: duplique o request de login, troque o corpo para o e-mail e a senha dele e use `"comum_token"` no script.

---

## Passo 4: Mandar o token nas rotas

Em cada request, abra a aba **Authorization**:

- **Type:** Bearer Token
- **Token:** `{{admin_token}}` ou `{{comum_token}}`, conforme quem você quer simular

O tipo **API Key** não serve para isso.

---

## Passo 5: Resultados esperados

### Com `{{comum_token}}` (COMMON_USER)

| Request | Esperado |
|---|---|
| `GET /user/v1/me` | 200, dados do próprio usuário |
| `PUT /user/v1/me` (corpo `{"Nome_completo": "Novo Nome"}`) | 200 |
| `GET /user/v1` | 403 |
| `GET /user/v1/{id}` | 403 |
| `PUT /user/v1/{id}` | 403 |

### Com `{{admin_token}}` (ADMIN)

| Request | Esperado |
|---|---|
| `GET /user/v1/me` | 200, dados do admin |
| `GET /user/v1` | 200, lista paginada |
| `GET /user/v1/{id}` | 200 |
| `PUT /user/v1/{id}` | 200 |

### Sem token

Qualquer rota protegida: **401**.

---

## Problemas comuns

| Sintoma | Causa provável |
|---|---|
| 401 no login | E-mail ou senha errados, ou JSON inválido. Os campos são `Email` e `Senha`, com a primeira letra maiúscula. |
| 401 em outra rota | Token ausente, ambiente não selecionado ou token expirado (`security.jwt.expire-length`). Faça o login de novo. |
| 403 inesperado para o admin | Confira no banco se o usuário tem mesmo a permissão ADMIN em `user_permission`. |
| `TypeError ... reading 'json'` | Script em **Before request**, na coleção ou na pasta. Deve ficar só em **After response** do login. |
| `admin_token` fica vazio | Ambiente não selecionado, ou o script não está em **After response**. |
| 409 no cadastro | E-mail ou CPF já existem no banco. Use outros. |
| 400 no cadastro de CPF | CPF inválido (dígitos verificadores errados). Exemplos válidos: `529.982.247-25`, `111.444.777-35`, `390.533.447-05`, `987.654.321-00`. |