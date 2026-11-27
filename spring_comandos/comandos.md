# Guia de comandos: rest-with-springboot-java

Guia de referência para compilar, rodar e testar o projeto (Spring Boot 3.4 + Maven + PostgreSQL + Flyway), com e sem Docker.

> **Como usar este guia:** os comandos estão em PowerShell (Windows). Onde aparecer `<algo-entre-sinais>`, troque pelo valor do seu projeto (por exemplo, o nome de um serviço do `docker-compose.yml`).

## Índice

1. [Antes de começar](#1-antes-de-começar)
2. [Rodar a aplicação](#2-rodar-a-aplicação)
3. [Compilar e empacotar (build)](#3-compilar-e-empacotar-build)
4. [Testes](#4-testes)
5. [Docker e Docker Compose](#5-docker-e-docker-compose)
6. [Fluxo recomendado antes de um commit](#6-fluxo-recomendado-antes-de-um-commit)
7. [Problemas comuns](#7-problemas-comuns)
8. [Cola rápida](#8-cola-rápida)

---

## 1. Antes de começar

### 1.1 Qual comando Maven usar

| Situação | Comando |
|---|---|
| Maven instalado na máquina | `mvn` |
| PowerShell, projeto com Maven Wrapper | `.\mvnw.cmd` |
| CMD (prompt de comando) | `mvnw.cmd` |
| Linux / macOS / Git Bash | `./mvnw` |

Neste guia uso `mvn` (assumindo que o Maven está instalado e configurado no PATH da sua máquina). Caso queira usar o **Maven Wrapper** (`mvnw`), que baixa a versão certa do Maven sozinho, basta trocar `mvn` por `.\mvnw.cmd`.

### 1.2 Conferir o ambiente

```powershell
java -version          # versão do Java em uso
mvn -v                 # versão do Maven e do Java que o Maven enxerga
docker --version       # só se for usar Docker
docker info            # confirma que o Docker está ligado (erro = Docker Desktop fechado)
```

### 1.3 Regra de ouro do PowerShell: aspas nos `-D`

No PowerShell, argumentos com ponto, como `-Dspring-boot.run.profiles=dev`, podem ser interpretados errado e gerar erros estranhos como `Unknown lifecycle phase ".run.profiles=dev"`.

**Solução: sempre coloque o argumento `-D...` entre aspas.**

```powershell
# Errado no PowerShell
mvn spring-boot:run -Dspring-boot.run.profiles=dev

# Certo
mvn spring-boot:run "-Dspring-boot.run.profiles=dev"
```

No CMD e no Git Bash as aspas não são obrigatórias, mas também funcionam.

### 1.4 Ciclo de vida do Maven (para entender os comandos)

Cada comando executa as fases anteriores. A ordem é:

```
clean (separada) | compile -> test -> package -> verify -> install
```

- `clean` apaga a pasta `target/` e não faz parte da sequência: ela roda só quando você pede.
- Pedir `package` já executa `compile` e `test` antes (a não ser que você pule os testes).

---

## 2. Rodar a aplicação

### 2.1 Direto pelo Maven (o mais usado no dia a dia)

```powershell
mvn spring-boot:run
```

Compila (se precisar) e sobe a aplicação. Para parar: `Ctrl + C`.

**Limpando antes (build do zero):**

```powershell
mvn clean spring-boot:run
```

### 2.2 Escolhendo o perfil (profile)

Os perfis (`dev`, `test`, etc.) escolhem qual `application-<perfil>.properties` é usado.

```powershell
# Pelo Maven
mvn spring-boot:run "-Dspring-boot.run.profiles=dev"

# Por variável de ambiente (vale só para esta janela do PowerShell)
$env:SPRING_PROFILES_ACTIVE = "dev"
mvn spring-boot:run
```

### 2.3 Passando propriedades e variáveis de ambiente

```powershell
# Trocar a porta
mvn spring-boot:run "-Dspring-boot.run.arguments=--server.port=8081"

# Várias propriedades de uma vez
mvn spring-boot:run "-Dspring-boot.run.arguments=--server.port=8081 --spring.profiles.active=dev"

# Variáveis de ambiente usadas pelo application.properties
$env:UPLOAD_DIR      = ".\uploads"
$env:CORS_ORIGINS    = "http://localhost:3000,http://localhost:5173"
$env:AVATAR_MAX_SIZE = "2MB"
mvn spring-boot:run

# Ver o valor de uma variável / apagar
$env:UPLOAD_DIR
Remove-Item Env:UPLOAD_DIR
```

> As variáveis definidas com `$env:` existem só na janela atual do PowerShell. Ao fechar a janela, elas somem.

### 2.4 Argumentos da JVM (memória, debug)

```powershell
# Limitar memória
mvn spring-boot:run "-Dspring-boot.run.jvmArguments=-Xms256m -Xmx512m"

# Abrir porta de debug (5005) para a IDE se conectar
mvn spring-boot:run "-Dspring-boot.run.jvmArguments=-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005"
```

### 2.5 Rodando o `.jar` empacotado

Simula como a aplicação roda em produção.

```powershell
# 1) Gerar o jar (pulando os testes)
mvn clean package -DskipTests

# 2) Descobrir o nome do jar
dir target\*.jar

# 3) Executar
java -jar target\<nome-do-jar>.jar

# Com perfil e porta
java -jar target\<nome-do-jar>.jar --spring.profiles.active=dev --server.port=8081
```

### 2.6 O que acontece na subida

- O **Flyway** valida e aplica as migrations pendentes automaticamente (o log mostra `Successfully validated N migrations`).
- Os dados de seed (`PersonTestDataConfig`, `BookTestDataConfig`, `OrderTestDataConfig`) verificam o banco e só criam o que falta.
- O banco precisa estar acessível **antes** de subir (veja a seção 5 se ele roda em Docker).

---

## 3. Compilar e empacotar (build)

| Objetivo | Comando |
|---|---|
| Só compilar | `mvn compile` |
| Apagar a pasta `target/` | `mvn clean` |
| Compilar do zero | `mvn clean compile` |
| Gerar o jar **com** testes | `mvn clean package` |
| Gerar o jar **sem rodar** testes | `mvn clean package -DskipTests` |
| Gerar o jar **sem compilar nem rodar** testes | `mvn clean package -Dmaven.test.skip=true` |
| Instalar no repositório local (`.m2`) | `mvn clean install` |
| Forçar atualização de dependências | `mvn clean package -U` |
| Sem internet (usa só o cache local) | `mvn -o clean package` |

### Diferença entre `-DskipTests` e `-Dmaven.test.skip=true`

| Opção | Compila os testes? | Executa os testes? |
|---|---|---|
| `-DskipTests` | Sim | Não |
| `-Dmaven.test.skip=true` | Não | Não |

Prefira `-DskipTests`: ele ainda detecta teste que não compila, o que ajuda a perceber problemas cedo.

### Quando usar `clean`

Use `clean` quando algo parecer "preso" em versão antiga: classe que você apagou ainda aparecendo, erro estranho depois de trocar de branch, mudança que não surte efeito. Ele apaga `target/` e força recompilar tudo.

---

## 4. Testes

### 4.1 Os dois tipos de teste do projeto

| Tipo | Exemplos | Precisa de Docker? |
|---|---|---|
| **Unitários / de camada** | `PersonDTOV2Test`, `PersonInsertDTOV2Test`, `PersonUpdateDTOV2Test`, `PersonServiceV1Test`, `PersonServiceV2Test`, `PersonControllerV2Test` | Não |
| **Integração com Testcontainers** | `ContextIntegrationTest`, `PersonControllerV1IntegrationTest`, `PersonControllerV2IntegrationTest`, `ContextIntegrationManualTest`, `OpenApiDocumentationIntegrationTest` | **Sim** |

Outros testes que não precisam de Docker: `CorsConfigTest` e `RestWithSpringbootJavaApplicationTests`. Este último conecta no PostgreSQL local (`localhost:5432`).

### 4.2 Rodar todos os testes

```powershell
mvn test
```

Com `clean` (do zero):

```powershell
mvn clean test
```

> Sem o Docker ligado, os testes de integração falham com `Could not find a valid Docker environment`. Isso **não** é erro do seu código. Veja 4.4.

### 4.3 Rodar uma parte dos testes

```powershell
# Uma classe
mvn test "-Dtest=PersonDTOV2Test"

# Um método específico
mvn test "-Dtest=PersonDTOV2Test#cpfMask_whenValueIsNull_writesNull"

# Vários métodos da mesma classe (separados por +)
mvn test "-Dtest=PersonDTOV2Test#equals*+cpfMask*"

# Várias classes (separadas por vírgula)
mvn test "-Dtest=PersonDTOV2Test,PersonInsertDTOV2Test,PersonUpdateDTOV2Test"

# Por padrão de nome (todos os testes de DTO)
mvn test "-Dtest=*DTOV2Test"

# Todos os testes de um pacote
mvn test "-Dtest=com.dinisjovete.restwithspringbootjava.services.person.v2.*Test"
```

### 4.4 Rodar **sem** os testes que precisam de Docker

A exclamação `!` na frente do padrão significa "exceto".

```powershell
mvn test "-Dtest=!*IntegrationTest,!ContextIntegrationManualTest"
```

O que isso faz:
- `!*IntegrationTest` exclui qualquer classe cujo nome termine em `IntegrationTest` (`ContextIntegrationTest`, `PersonControllerV1IntegrationTest`, `PersonControllerV2IntegrationTest`, `OpenApiDocumentationIntegrationTest`).
- `!ContextIntegrationManualTest` exclui o teste manual, que tem outro sufixo.

Do zero:

```powershell
mvn clean test "-Dtest=!*IntegrationTest,!ContextIntegrationManualTest"
```

> **Se você criar um teste de integração novo**, mantenha o sufixo `IntegrationTest` no nome. Assim esse comando continua funcionando sem ajuste.

### 4.5 Rodar **somente** os testes que usam Docker

```powershell
mvn test "-Dtest=*IntegrationTest,ContextIntegrationManualTest"
```

Antes, confirme que o Docker está ligado (`docker info`).

### 4.6 Rodar os testes pulando o `clean` ou com mais informação

```powershell
# Menos ruído no console
mvn -q test "-Dtest=!*IntegrationTest,!ContextIntegrationManualTest"

# Mostra o stack trace completo dos erros do Maven
mvn test -e

# Log de depuração do Maven (muito detalhado, só para investigar)
mvn test -X

# Repetir um teste que falha de forma intermitente (até 2 tentativas extras)
mvn test "-Dsurefire.rerunFailingTestsCount=2"
```

### 4.7 Onde ver os resultados

Os relatórios ficam em:

```
target\surefire-reports\
```

- Arquivos `.txt`: resumo e erro de cada classe de teste.
- Arquivos `.xml`: formato para ferramentas de CI.

Abrir a pasta no Explorer:

```powershell
explorer target\surefire-reports
```

### 4.8 Como ler o resultado

No final do log:

```
Tests run: 237, Failures: 3, Errors: 14, Skipped: 0
```

| Termo | Significa |
|---|---|
| **Failures** | O teste rodou e o resultado **não foi o esperado** (`assertEquals` falhou). |
| **Errors** | Aconteceu uma **exceção** inesperada (NullPointerException, Docker indisponível, etc.). |
| **Skipped** | O teste foi ignorado (`@Disabled`). |

Quando o log mostra `BUILD FAILURE`, procure a seção `Results:` perto do fim, que lista cada teste com problema.

---

## 5. Docker e Docker Compose

### 5.1 Subir o ambiente do projeto

```powershell
# Constrói a imagem e sobe tudo (deixa o terminal preso aos logs)
docker compose up --build

# Em segundo plano (libera o terminal)
docker compose up --build -d
```

Pré-requisito: o arquivo `.env` precisa existir na raiz do projeto, ao lado do `docker-compose.yml`.

### 5.2 Ver o que está rodando

```powershell
docker compose ps                    # serviços e estado
docker compose config --services     # lista os nomes dos serviços
docker compose config                # mostra o compose já com as variáveis do .env aplicadas
```

### 5.3 Logs

```powershell
docker compose logs                          # logs de todos os serviços
docker compose logs -f                       # acompanhando em tempo real (Ctrl + C sai)
docker compose logs -f <nome-do-servico>     # só de um serviço
docker compose logs --tail 100 <nome-do-servico>
```

### 5.4 Parar, reiniciar e reconstruir

```powershell
docker compose stop                  # para os containers (mantém tudo)
docker compose start                 # liga de novo os parados
docker compose restart               # reinicia
docker compose down                  # para e REMOVE containers e rede (dados do volume continuam)
docker compose down -v               # remove também os VOLUMES
docker compose build --no-cache      # reconstrói a imagem sem usar cache
docker compose up --build --force-recreate
```

> **Atenção com `down -v`:** apaga os volumes, o que normalmente significa **apagar os dados do banco** que está no container. Use só quando quiser recomeçar do zero.

### 5.5 Entrar no banco dentro do container

```powershell
docker compose exec <servico-do-banco> psql -U <usuario> -d rest_with_springboot_java
```

Comandos úteis dentro do `psql`:

```
\dt                       -- lista as tabelas
\d person                 -- descreve a tabela person
SELECT * FROM flyway_schema_history;   -- migrations já aplicadas
\q                        -- sai
```

### 5.6 Docker e os testes

Os testes de integração usam o **Testcontainers**, que sobe um PostgreSQL temporário sozinho. Para eles funcionarem:

1. Abra o **Docker Desktop** e espere ele ficar pronto (ícone sem animação).
2. Confirme com `docker info`: se der erro, o Docker não está disponível.
3. Rode `mvn test`.

Sem Docker, use o comando da seção 4.4.

### 5.7 Aplicação local x aplicação no Docker

| Onde a aplicação roda | Host do banco |
|---|---|
| Direto na sua máquina (`spring-boot:run`) | `localhost` |
| Dentro do Docker Compose | o **nome do serviço** do banco (não `localhost`) |

Dentro de um container, `localhost` é o próprio container, e não a sua máquina. Por isso a URL do banco costuma mudar entre os dois modos.

---

## 6. Fluxo recomendado antes de um commit

```powershell
# 1) Build do zero + testes que não dependem de Docker (rápido)
mvn clean test "-Dtest=!*IntegrationTest,!ContextIntegrationManualTest"

# 2) Ligue o Docker Desktop e confirme
docker info

# 3) Suíte completa (inclui integração com banco real)
mvn clean test

# 4) Garanta que o jar é gerado
mvn clean package -DskipTests

# 5) Confira o que vai no commit
git status
git diff
```

O passo 1 é o que você roda várias vezes ao dia. O passo 3 vale rodar pelo menos uma vez antes de fechar uma mudança, porque só ele valida o fluxo com o PostgreSQL de verdade.

---

## 7. Problemas comuns

| Sintoma | Causa provável | O que fazer |
|---|---|---|
| `Could not find a valid Docker environment` | Docker Desktop fechado ou ainda iniciando | Abrir o Docker Desktop, esperar, conferir com `docker info`. Ou usar o comando sem Docker (4.4). |
| `Unknown lifecycle phase ".run.profiles=dev"` | `-D...` sem aspas no PowerShell | Colocar o argumento entre aspas (1.3). |
| `Port 8080 was already in use` | Outra aplicação usando a porta | Ver abaixo. |
| `Connection refused` ao subir a aplicação | Banco desligado ou na porta errada | Ligar o PostgreSQL (ou `docker compose up -d`) e conferir host/porta. |
| Porta `5432` já em uso ao subir o compose | PostgreSQL local já ocupa a porta | Parar o Postgres local ou mudar a porta mapeada no compose. |
| Mudança no código "não aparece" | Classes antigas em `target/` | Rodar com `clean`. |
| Passa na IDE e falha no Maven (ou o contrário) | Ambientes diferentes (Java, perfil, variáveis) | Rodar `mvn -v` e comparar o Java; conferir o perfil ativo. |
| `WARNING: A restricted method in java.lang.System has been called` | Aviso do Tomcat com Java recente | Inofensivo, pode ignorar. |
| `Flyway upgrade recommended: PostgreSQL X is newer...` | Versão do PostgreSQL mais nova que a testada pelo Flyway | Aviso, não erro. Funciona normalmente. |

### Descobrir e encerrar quem está usando a porta 8080

```powershell
# Descobre o PID do processo
netstat -ano | findstr :8080

# Encerra o processo (troque 1234 pelo PID encontrado)
taskkill /PID 1234 /F
```

Ou suba a aplicação em outra porta:

```powershell
mvn spring-boot:run "-Dspring-boot.run.arguments=--server.port=8081"
```

---

## 8. Cola rápida

| Quero... | Comando |
|---|---|
| Rodar a aplicação | `mvn spring-boot:run` |
| Rodar do zero | `mvn clean spring-boot:run` |
| Rodar com perfil `dev` | `mvn spring-boot:run "-Dspring-boot.run.profiles=dev"` |
| Só compilar | `mvn compile` |
| Limpar o build | `mvn clean` |
| Gerar o jar sem testes | `mvn clean package -DskipTests` |
| Gerar o jar com testes | `mvn clean package` |
| Rodar todos os testes | `mvn test` |
| Rodar testes **sem** Docker | `mvn test "-Dtest=!*IntegrationTest,!ContextIntegrationManualTest"` |
| Rodar **só** testes com Docker | `mvn test "-Dtest=*IntegrationTest,ContextIntegrationManualTest"` |
| Rodar uma classe de teste | `mvn test "-Dtest=PersonDTOV2Test"` |
| Rodar um método de teste | `mvn test "-Dtest=PersonDTOV2Test#nomeDoMetodo"` |
| Subir tudo no Docker | `docker compose up --build` |
| Subir em segundo plano | `docker compose up --build -d` |
| Ver logs | `docker compose logs -f` |
| Parar o Docker Compose | `docker compose down` |
| Recomeçar do zero (apaga dados) | `docker compose down -v` |
| Conferir se o Docker está ligado | `docker info` |