# Person, User e Login: três conceitos diferentes

> Guia conceitual do projeto `restwithspringbootjava`.
> Objetivo: entender **o que cada um representa**, por que parecem a mesma coisa e **como decidir onde cada dado deve ficar**.

---

## Sumário

1. [Resumo em três frases](#1-resumo-em-três-frases)
2. [Analogia: a empresa](#2-analogia-a-empresa)
3. [Comparação lado a lado](#3-comparação-lado-a-lado)
4. [Person em detalhe](#4-person-em-detalhe)
5. [User em detalhe](#5-user-em-detalhe)
6. [Login em detalhe (não é uma entidade)](#6-login-em-detalhe-não-é-uma-entidade)
7. [Exemplos práticos](#7-exemplos-práticos)
8. [Como está o projeto hoje](#8-como-está-o-projeto-hoje)
9. [O desenho profissional](#9-o-desenho-profissional)
10. [Regra para decidir onde um dado deve ficar](#10-regra-para-decidir-onde-um-dado-deve-ficar)
11. [Dúvidas comuns](#11-dúvidas-comuns)
12. [Glossário](#12-glossário)

---

## 1. Resumo em três frases

| Conceito | Em uma frase |
|---|---|
| **Person** | **Quem é a pessoa** para o negócio: CPF, endereço, livros, pedidos. |
| **User** | **A conta de acesso**: login, senha (hash), status e permissões. |
| **Login** | **A ação de entrar**: confere o User e entrega um token. |

> Person e User são **dados guardados no banco**. Login é um **processo** (uma ação), e o resultado dele é um token. Por isso o login não tem tabela própria.

---

## 2. Analogia: a empresa

Imagine uma empresa:

```
 FICHA DO FUNCIONÁRIO        CRACHÁ DE ACESSO            CATRACA NA PORTARIA
 (RH guarda)                 (segurança emite)           (ação de entrar)
 ────────────────────        ──────────────────────      ───────────────────────
 Nome completo               Número do crachá            Funcionário encosta o
 CPF                         Senha do crachá             crachá
 Endereço                    Ativo ou bloqueado?         A catraca confere
 Data de nascimento          Quais portas abre?          Libera ou nega
 Cargo, projetos...
        │                            │                            │
     PERSON                        USER                        LOGIN
```

- A **ficha do RH** existe mesmo que a pessoa nunca receba um crachá. Um fornecedor, um autor convidado, um cliente: todos têm ficha, e nem todos entram no prédio.
- O **crachá** só diz *quem pode entrar e onde*. Não guarda o endereço de ninguém.
- A **catraca** não guarda nada: ela só **confere o crachá na hora** e libera ou nega.

---

## 3. Comparação lado a lado

| | **Person** | **User** | **Login** |
|---|---|---|---|
| Natureza | Entidade (dados) | Entidade (dados) | Processo (ação) |
| Tabela no banco | `person` | `users` (+ `permission`, `user_permission`) | **Nenhuma** |
| Pergunta que responde | *Quem é essa pessoa?* | *Quem pode entrar e fazer o quê?* | *Esta senha confere agora?* |
| Dados típicos | CPF, e-mail, telefone, endereço, nascimento, avatar | login, hash da senha, status da conta, permissões | login e senha (entrada), token (saída) |
| Endpoint | `/person/v2` | `/user/v1` | `/auth/signin` |
| DTOs | `PersonDTOV2`, `PersonInsertDTOV2`, `PersonUpdateDTOV2`, `PersonPatchDTOV2` | `UserDTO`, `UserInsertDTO`, `UserUpdateDTO` | `LoginDTO`, `TokenDTO` |
| Service | `PersonServiceV2` | `UserService` (cadastro) e `UserDetailsServiceImpl` (ponte com o Spring) | `AuthService` |
| Quem lê esses dados | Regras de negócio (livros, pedidos) | O Spring Security | O `AuthenticationManager` |
| Existe sem os outros? | Sim (autor sem acesso ao sistema) | Em geral aponta para uma pessoa | Só faz sentido se existir um User |
| Dura quanto tempo? | Enquanto a pessoa existir no negócio | Enquanto a conta existir | Um instante (e o token vale até expirar) |

---

## 4. Person em detalhe

**Person é o cadastro de quem participa do negócio.**

Dados que pertencem a ela:

```
Nome e sobrenome, data de nascimento, CPF, telefone, e-mail,
endereço, gênero, avatar
```

E tudo que **se relaciona** com essa pessoa no negócio:

```
Person ──< Book   (um autor tem vários livros)
Person ──< Order  (um cliente faz vários pedidos)
```

Perguntas que a Person responde:

- "Qual é o CPF do autor deste livro?"
- "Quais pedidos esta cliente fez?"
- "Qual o endereço de entrega?"

Perceba que **nenhuma dessas perguntas envolve senha ou permissão**.

---

## 5. User em detalhe

**User é a conta que dá acesso ao sistema.**

Dados que pertencem a ele:

```
user_name (login), password (HASH), account_non_expired,
account_non_locked, credentials_non_expired, enabled,
permissions (perfis: COMMON_USER, ADMIN...)
```

Ele existe para responder ao Spring Security:

| O Spring pergunta | O User responde com |
|---|---|
| Qual é o login? | `getUsername()` |
| Qual é o hash da senha? | `getPassword()` |
| A conta está liberada? | `isEnabled()`, `isAccountNonLocked()`... |
| O que esta conta pode fazer? | `getAuthorities()` (as `Permission`) |

Perguntas que o User responde:

- "A conta do domingos está ativa?"
- "O domingos é ADMIN?"
- "Bloqueie esta conta."

Perceba que **nenhuma dessas perguntas envolve CPF, endereço ou pedidos**.

---

## 6. Login em detalhe (não é uma entidade)

**Login é o ato de provar quem você é.** Não é guardado no banco: acontece, entrega um token e termina.

```
 Cliente                                   API
    │  POST /auth/signin                    │
    │  { "Login": "...", "Senha": "..." }   │
    │──────────────────────────────────────►│
    │                                       │  1. busca o User pelo login
    │                                       │  2. compara a senha com o hash
    │                                       │  3. confere se a conta está liberada
    │                                       │  4. gera o token (JWT)
    │◄──────────────────────────────────────│
    │  200 { "Token_de_acesso": "eyJ..." }  │
```

O que o login **usa**: o `User`.
O que o login **entrega**: um `TokenDTO` (que não é uma entidade, é só a resposta).
O que o login **não toca**: a `Person`.

---

## 7. Exemplos práticos

### Exemplo 1: autor sem acesso ao sistema

Machado de Assis foi cadastrado como autor de livros.

| Existe na tabela | Existe? |
|---|---|
| `person` | Sim (nome, CPF, livros) |
| `users` | **Não** |

Ele **não precisa** de login: aparece em listagens, tem livros, mas ninguém entra no sistema como ele.
Isto só é possível porque **Person e User são coisas separadas**.

### Exemplo 2: funcionário que administra o sistema

A Ana, da equipe, precisa gerenciar usuários.

| Existe na tabela | Existe? |
|---|---|
| `person` | Sim (dados da Ana) |
| `users` | Sim (`ana.admin`, hash, `enabled = true`, permissão `ADMIN`) |

Ao fazer login, ela recebe um token. O token diz **"sou a ana.admin"**. A API consulta o `User` e vê que ela é `ADMIN`.

### Exemplo 3: a mesma informação, em lugares diferentes

**JSON de uma Person** (cadastro do negócio):

```json
{
  "firstName": "Ana",
  "lastName": "Souza",
  "birthDate": "12/03/1990",
  "cpf": "12345678900",
  "phone": "+55 11 99999-9999",
  "email": "ana@email.com",
  "address": "São Paulo - SP",
  "gender": "Female"
}
```

**JSON de um User** (conta de acesso, `POST /user/v1`):

```json
{
  "Login": "ana.admin",
  "Nome_completo": "Ana Souza",
  "Senha": "minhaSenha123"
}
```

**JSON do Login** (`POST /auth/signin`) e a resposta:

```json
{ "Login": "ana.admin", "Senha": "minhaSenha123" }
```

```json
{
  "Login": "ana.admin",
  "Autenticado": true,
  "Criado_em": "2026-12-16T21:00:00Z",
  "Expira_em": "2026-12-16T22:00:00Z",
  "Token_de_acesso": "eyJhbGciOiJIUzI1NiJ9...."
}
```

Repare no que **não aparece** em cada um: o User não tem CPF nem endereço; a Person não tem login nem permissão; o Login não é guardado em lugar nenhum.

### Exemplo 4: o caminho completo de uma compra

```
1. Cadastro        POST /user/v1       cria a conta (User)
2. Login           POST /auth/signin   prova quem é ──► recebe o token
3. Comprar         POST /order/...     envia o token
                   │
                   ├─ o filtro JWT identifica o User ("ana.admin")
                   └─ o pedido pertence à Person dela  (dado de negócio)
```

O User responde **"posso entrar?"**. A Person responde **"de quem é este pedido?"**.

---

## 8. Como está o projeto hoje

Hoje as duas camadas existem, mas **não estão ligadas**, e a `Person` carrega dois campos de acesso: `password` e `role`.

```
        PERSON                          USER
   ┌───────────────┐              ┌───────────────┐
   │ firstName     │              │ userName      │
   │ cpf, email... │              │ password(hash)│
   │ password  ◄───┼── repetido ──┼─► password    │
   │ role      ◄───┼── repetido ──┼─► permissions │
   └───────────────┘              └───────────────┘
        sem ligação entre as duas tabelas
```

Consequências práticas:

| Situação | O que acontece |
|---|---|
| Cadastrar uma pessoa em `POST /person/v2` | A Person é criada, **mas não existe User**: ela **não consegue fazer login** |
| Cadastrar `role: ADMIN` na Person | **Nenhum efeito na API**: o Spring só olha as `Permission` do User |
| Cadastrar um User em `POST /user/v1` | A conta existe e loga, mas **não há Person** ligada a ela (sem CPF, sem pedidos) |
| Dois cadastros para a mesma pessoa | Duas senhas e dois "perfis" para a mesma pessoa, sem relação |

> A `Person` **também faz o hash** da senha (BCrypt). A diferença **não** é que o User seja mais seguro no hash. É que **só a tabela `users` participa da autenticação**: o `UserDetailsServiceImpl` busca em `users`, nunca em `person`.

Não é um defeito de funcionamento: cada camada funciona sozinha e está estável. É um **ponto de evolução do desenho**.

---

## 9. O desenho profissional

Em sistemas reais, as duas coisas ficam **separadas e ligadas** por uma relação 1:1:

```
   USERS (credencial)                    PERSON (dados do negócio)
 ┌─────────────────────┐              ┌───────────────────────────┐
 │ id                  │              │ id                        │
 │ user_name           │              │ first_name, last_name     │
 │ password (hash)     │              │ cpf, email, phone         │
 │ enabled, locked ... │              │ address, avatar           │
 │ person_id  ─────────┼─── 1 : 1 ───►│ (sem password, sem role)  │
 └─────────────────────┘              └───────────────────────────┘
        │                                       │
        └─ permissões (ADMIN...)                └─ livros, pedidos
```

Exemplo ilustrativo da ligação no banco (como **seria**, não é para executar agora):

```sql
-- users passa a apontar para a pessoa dona da conta
ALTER TABLE users
    ADD COLUMN person_id BIGINT UNIQUE,
    ADD CONSTRAINT fk_users_person
        FOREIGN KEY (person_id) REFERENCES person (id);
```

Ganhos desse desenho:

| Ganho | Por quê |
|---|---|
| **Uma única fonte de verdade para o acesso** | "Quem é admin" fica só em `Permission` |
| **Uma única senha por pessoa** | Sem hash duplicado em duas tabelas |
| **Pessoa sem conta é possível** | Autor, fornecedor, cliente sem login |
| **Conta bloqueada não apaga o histórico** | Os pedidos continuam ligados à Person |
| **Dados sensíveis isolados** | Hash de senha fica numa tabela só, com menos pontos de vazamento |

### A Person precisa de senha ou de hash?

**Não. No desenho profissional, a Person nunca precisa de `password` nem de hash.**

| Campo | Fica na Person? | Onde fica |
|---|---|---|
| `password` (hash) | **Não** | `User` |
| `role` (perfil de acesso) | **Não** | `User` (como `Permission`) |
| CPF, e-mail, endereço, avatar | Sim | `Person` |

A razão: senha e perfil servem para **entrar no sistema**, e quem participa da autenticação é só o `User`. A Person guarda apenas dados do negócio.

**A única exceção** seria o desenho em que a própria Person é a entidade de login e **não existe um User separado**. Foi assim que o projeto começou. Como agora existe o `User`, os dois campos na Person ficaram **redundantes** (e sem efeito no login, como mostra o capítulo 8).

#### O que muda quando for retirar `password` e `role` da Person

Não é uma mudança pequena, por isso é um passo próprio, para depois de fechar e testar o login:

| Onde | O que muda |
|---|---|
| Banco | Migration removendo as colunas `password` e `role` de `person` (e criando a ligação com `users`) |
| Entidade `Person` | Remover os atributos e os acessos a eles |
| DTOs de entrada da Person | Remover `password` e `role` (Insert, Update, Patch) |
| `PersonServiceV2` | O `create` e o `massCreation` deixam de aplicar hash e de definir o role padrão |
| Importação CSV/XLSX | Tirar as colunas de senha e perfil do arquivo e dos importers |
| Testes | Ajustar os testes e as fábricas de dados que preenchem esses campos |

Enquanto isso não for feito, os campos continuam no projeto sem causar problema: só não têm efeito no login.

---

## 10. Regra para decidir onde um dado deve ficar

Faça a pergunta: **este dado é sobre quem a pessoa é para o negócio, ou sobre como ela entra no sistema?**

| O dado é... | Vai para |
|---|---|
| Sobre a pessoa para o negócio (nome, CPF, endereço, avatar) | **Person** |
| Sobre como entrar ou o que pode fazer (login, hash, perfis, conta bloqueada) | **User** |
| O ato de entrar (senha digitada, token gerado) | **Login** (não é guardado) |

Teste rápido com exemplos:

| Dado | Pertence a |
|---|---|
| CPF | Person |
| Endereço de entrega | Person |
| Avatar | Person |
| Livros que escreveu | Person |
| Hash da senha | User |
| Conta bloqueada por tentativas erradas | User |
| Perfil ADMIN | User |
| Senha digitada na tela | Login |
| Token JWT | Login |
| Data de expiração do token | Login |

---

## 11. Dúvidas comuns

**"Se Person e User têm 'nome', não são a mesma coisa?"**
Parecem, porque ambos têm nome. Mas o `fullName` do User é só um rótulo da conta, e a Person guarda a identidade completa (nome, sobrenome, CPF). O desenho ideal tem a Person como dona dos dados e o User como a credencial dela.

**"O `role` da Person dá permissão na API?"**
Não. A autorização usa só as `Permission` do **User**. O `role` da Person hoje não é consultado pela segurança.

**"Posso fazer login com uma Person?"**
Não. O login busca só em `users`. Para uma Person logar, ela precisa ter um User.

**"Posso ter um User sem Person?"**
Hoje sim (é o que o projeto permite). No desenho profissional, todo User aponta para a Person dona da conta, embora uma conta técnica (de sistema) possa não ter.

**"Por que o login não tem tabela?"**
Porque é uma ação, não um dado. O JWT é *stateless*: o servidor não guarda "quem está logado". O estado fica dentro do token, com o cliente.

**"Preciso mudar o projeto agora?"**
Não. Cada camada funciona isolada e está estável. A ligação User <-> Person é uma evolução natural, para fazer depois de fechar e testar o login.

---

## 12. Glossário

| Termo | Significado |
|---|---|
| **Person** | Entidade que guarda os dados cadastrais de alguém no negócio |
| **User** | Entidade que guarda a conta de acesso (credencial) |
| **Login / signin** | Processo de autenticação que gera um token |
| **Credencial** | Login + senha usados para provar identidade |
| **Autenticação** | Provar quem você é |
| **Autorização** | Definir o que você pode fazer |
| **Permission** | Perfil de acesso de um User (`COMMON_USER`, `ADMIN`) |
| **Token (JWT)** | "Crachá" digital emitido no login e enviado nas requisições |
| **Relação 1:1** | Um registro de uma tabela se liga a no máximo um de outra |
| **Chave estrangeira (FK)** | Coluna que aponta para o `id` de outra tabela |
| **Fonte única de verdade** | Cada informação guardada em um só lugar |