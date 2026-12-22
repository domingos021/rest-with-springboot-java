# Como ler este JWT

O token é uma sequência de três partes separadas por pontos (`.`):

```text
CABECALHO.PAYLOAD.ASSINATURA
```

No token enviado, a divisão é:

```text
eyJhbGciOiJIUzM4NCJ9
.
eyJzdWIiOiJkb21pbmdvc2pvdmV0ZWFkbWluQGdtYWlsLmNvbSIsInJvbGVzIjpbIkFETUlOIl0sImlhdCI6MTc5Nzk1OTEzNSwiZXhwIjoxNzk3OTYyNzM1fQ
.
kvkNdUPedXdJrPejvSR5MuNDOm1XNGZKVCETlW9qyBPsJwBlw7dCngonRD9uFmLS
```

Os dois primeiros trechos usam Base64URL. Ao decodificá-los, conseguimos ler o cabeçalho e o payload. A terceira parte é a assinatura: ela não é texto descritivo e não revela diretamente os dados do usuário.

## 1. Cabeçalho

Trecho codificado:

```text
eyJhbGciOiJIUzM4NCJ9
```

Decodificado:

```json
{
  "alg": "HS384"
}
```

- `alg` é o nome do campo que indica o algoritmo da assinatura.
- `HS384` é o valor desse campo. Ele indica HMAC com SHA-384.

## 2. Payload

Trecho codificado:

```text
eyJzdWIiOiJkb21pbmdvc2pvdmV0ZWFkbWluQGdtYWlsLmNvbSIsInJvbGVzIjpbIkFETUlOIl0sImlhdCI6MTc5Nzk1OTEzNSwiZXhwIjoxNzk3OTYyNzM1fQ
```

Decodificado:

```json
{
  "sub": "domingosjoveteadmin@gmail.com",
  "roles": ["ADMIN"],
  "iat": 1797959135,
  "exp": 1797962735
}
```

Cada conclusão vem de um campo específico:

| Informação | Campo no payload | Valor decodificado | Significado |
|---|---|---|---|
| Usuário | `sub` | `domingosjoveteadmin@gmail.com` | Subject: identidade representada pelo token. |
| Autoridade incluída no token | `roles` | `ADMIN` | Lista de roles gravada no payload. |
| Emissão | `iat` | `1797959135` | Instante em que o token foi emitido, como timestamp Unix em segundos. |
| Expiração | `exp` | `1797962735` | Instante em que o token expira, como timestamp Unix em segundos. |

Não é possível localizar cada letra do e-mail diretamente no texto codificado olhando caractere por caractere. O trecho inteiro é codificado em Base64URL; ao decodificar o payload como JSON, o valor associado a `sub` aparece como o e-mail.

## 3. Conversão dos timestamps

`iat` e `exp` são timestamps Unix: quantidade de segundos desde 1º de janeiro de 1970 em UTC. Convertidos para data e hora:

- `iat = 1797959135` → **22/12/2026 às 17:05:35 UTC**.
- `exp = 1797962735` → **22/12/2026 às 18:05:35 UTC**.

A diferença é `3600` segundos, portanto o token tem duração de **1 hora**. No horário de Brasília (UTC−3), esses horários correspondem a 14:05:35 e 15:05:35, respectivamente.

## 4. Assinatura e limite da leitura

A terceira parte é a assinatura do JWT. Ela serve para que o servidor verifique se o token foi assinado com a chave correta e se o conteúdo não foi alterado.

Decodificar o cabeçalho e o payload permite ler os dados, mas **não comprova que a assinatura é válida**. Para verificar isso é necessário usar a chave configurada no servidor, por exemplo a mesma chave que o código fornece a `verifyWith(key)`.

## Correção da data informada anteriormente

Eu havia indicado 23/12/2026, mas isso estava um dia adiantado. A conversão correta dos valores `iat` e `exp` é **22/12/2026 UTC**.
