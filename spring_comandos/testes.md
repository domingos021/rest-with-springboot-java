# Guia Prático de Comandos: `rest-with-springboot-java`

Referência rápida e organizada para compilar, executar testes (unitários, específicos ou de integração com Docker) e subir a aplicação Spring Boot 3.4 no PowerShell (Windows).

> **Regra de ouro no PowerShell:** sempre envolva argumentos `-D...` que contenham pontos (`.`), vírgulas (`,`) ou exclamações (`!`) entre aspas duplas. Exemplo: `"-Dtest=PersonDTOV2Test"`.

---

## Índice

1. [Rodar a aplicação](#1-rodar-a-aplicação)
2. [Rodar a aplicação junto com os testes](#2-rodar-a-aplicação-junto-com-os-testes)
3. [Rodar testes (sem Docker, com Docker e específicos)](#3-rodar-testes-sem-docker-com-docker-e-específicos)
4. [Compilar, limpar e gerar o `.jar`](#4-compilar-limpar-e-gerar-o-jar)
5. [Docker e Docker Compose](#5-docker-e-docker-compose)
6. [Fluxo recomendado antes de um commit](#6-fluxo-recomendado-antes-de-um-commit)
7. [Cola rápida](#7-cola-rápida)

---

## 1. Rodar a aplicação

### 1.1 Subida padrão (usa o PostgreSQL local em `localhost:5432`)

```powershell
mvn spring-boot:run
```

### 1.2 Limpando o build antes de subir

```powershell
mvn clean spring-boot:run
```

### 1.3 Escolhendo o perfil (`dev`, `test`, etc.)

```powershell
# Passando o perfil direto no comando
mvn spring-boot:run "-Dspring-boot.run.profiles=dev"

# Ou definindo na sessão atual do PowerShell
$env:SPRING_PROFILES_ACTIVE = "dev"
mvn spring-boot:run
```

### 1.4 Subindo em outra porta ou com variáveis de ambiente

```powershell
# Trocar a porta para 8081
mvn spring-boot:run "-Dspring-boot.run.arguments=--server.port=8081"

# Porta + perfil juntos
mvn spring-boot:run "-Dspring-boot.run.arguments=--server.port=8081 --spring.profiles.active=dev"

# Variáveis de ambiente da aplicação (valem só nesta janela do terminal)
$env:UPLOAD_DIR      = ".\uploads"
$env:CORS_ORIGINS    = "http://localhost:3000,http://localhost:5173"
$env:AVATAR_MAX_SIZE = "2MB"
mvn spring-boot:run
```

> Para encerrar a aplicação em execução, pressione `Ctrl + C`.

---

## 2. Rodar a aplicação junto com os testes

O Maven executa as fases na ordem declarada. Se qualquer teste falhar, o build é interrompido e a aplicação **não** sobe.

### 2.1 Rodar testes unitários (sem Docker) e subir a aplicação

Ideal para o dia a dia quando o Docker Desktop está desligado:

```powershell
mvn test "-Dtest=!*IntegrationTest,!ContextIntegrationManualTest" spring-boot:run
```

Com `clean` e perfil `dev`:

```powershell
mvn clean test "-Dtest=!*IntegrationTest,!ContextIntegrationManualTest" spring-boot:run "-Dspring-boot.run.profiles=dev"
```

### 2.2 Rodar todos os testes (incluindo integração com Docker) e subir a aplicação

Requer o **Docker Desktop** aberto e ativo (`docker info` sem erro):

```powershell
mvn test spring-boot:run
```

Com `clean` e perfil `dev`:

```powershell
mvn clean test spring-boot:run "-Dspring-boot.run.profiles=dev"
```

### 2.3 Rodar apenas uma classe de teste específica e subir a aplicação

```powershell
mvn test "-Dtest=PersonDTOV2Test" spring-boot:run
```

---

## 3. Rodar testes (sem Docker, com Docker e específicos)

### 3.1 Estrutura dos testes no projeto

| Categoria | Classes de exemplo no projeto | Precisa de Docker? |
|---|---|---|
| **Unitários / Camada** | `PersonDTOV2Test`, `PersonInsertDTOV2Test`, `PersonUpdateDTOV2Test`, `PersonServiceV1Test`, `PersonServiceV2Test`, `PersonControllerV2Test`, `CorsConfigTest` | **Não** |
| **Contexto local** | `RestWithSpringbootJavaApplicationTests` | **Não** (usa PostgreSQL local) |
| **Integração (Testcontainers)** | `ContextIntegrationTest`, `PersonControllerV1IntegrationTest`, `PersonControllerV2IntegrationTest`, `ContextIntegrationManualTest`, `OpenApiDocumentationIntegrationTest` | **Sim** |

### 3.2 Rodar todos os testes **sem** Docker

Exclui todas as classes terminadas em `IntegrationTest` e o `ContextIntegrationManualTest`:

```powershell
mvn test "-Dtest=!*IntegrationTest,!ContextIntegrationManualTest"
```

Com recompilação limpa (`clean`):

```powershell
mvn clean test "-Dtest=!*IntegrationTest,!ContextIntegrationManualTest"
```

> Caso o PostgreSQL local também esteja parado e você queira pular o teste de contexto completo, adicione `,!RestWithSpringbootJavaApplicationTests` dentro das aspas.

### 3.3 Rodar **todos** os testes (unitários + integração com Docker)

Confirme antes se o Docker está ativo com `docker info`:

```powershell
mvn test
```

Ou do zero:

```powershell
mvn clean test
```

### 3.4 Rodar **somente** os testes de integração com Docker

```powershell
mvn test "-Dtest=*IntegrationTest,ContextIntegrationManualTest"
```

### 3.5 Rodar uma classe de teste específica

```powershell
# Apenas os testes do DTO v2
mvn test "-Dtest=PersonDTOV2Test"

# Apenas os testes do Service v2
mvn test "-Dtest=PersonServiceV2Test"

# Apenas os testes do Controller v2
mvn test "-Dtest=PersonControllerV2Test"
```

### 3.6 Rodar um método específico dentro de uma classe

Use `#` entre o nome da classe e o nome do método:

```powershell
# Um método exato
mvn test "-Dtest=PersonDTOV2Test#cpfMask_whenValueIsShorterThanEleven_returnsTotalMask"

# Vários métodos da mesma classe (separados por +)
mvn test "-Dtest=PersonDTOV2Test#equals*+cpfMask*+emailMask*"
```

### 3.7 Rodar múltiplas classes ou por pacote

```powershell
# Várias classes separadas por vírgula
mvn test "-Dtest=PersonDTOV2Test,PersonInsertDTOV2Test,PersonUpdateDTOV2Test"

# Todas as classes que terminam com DTOV2Test
mvn test "-Dtest=*DTOV2Test"

# Todos os testes de um pacote específico
mvn test "-Dtest=com.dinisjovete.restwithspringbootjava.services.person.v2.*Test"
```

### 3.8 Opções úteis de diagnóstico nos testes

```powershell
# Modo silencioso (mostra apenas erros e resumo)
mvn -q test "-Dtest=!*IntegrationTest,!ContextIntegrationManualTest"

# Exibe o stack trace completo em caso de erro no Maven
mvn test -e "-Dtest=PersonDTOV2Test"
```

---

## 4. Compilar, limpar e gerar o `.jar`

| Objetivo | Comando |
|---|---|
| Apagar a pasta `target/` | `mvn clean` |
| Apenas compilar o código | `mvn compile` |
| Compilar do zero | `mvn clean compile` |
| Gerar o `.jar` rodando todos os testes | `mvn clean package` |
| Gerar o `.jar` rodando apenas testes sem Docker | `mvn clean package "-Dtest=!*IntegrationTest,!ContextIntegrationManualTest"` |
| Gerar o `.jar` pulando a execução dos testes | `mvn clean package -DskipTests` |
| Forçar atualização de dependências remotas | `mvn clean package -U` |

### Executar o `.jar` empacotado

```powershell
mvn clean package -DskipTests
java -jar target\rest-with-springboot-java-0.0.1-SNAPSHOT.jar
```

---

## 5. Docker e Docker Compose

### 5.1 Verificar se o Docker está ativo

```powershell
docker info
```

### 5.2 Subir e parar o ambiente via Compose

```powershell
# Construir imagens e subir em segundo plano
docker compose up --build -d

# Acompanhar logs em tempo real (Ctrl + C para sair dos logs)
docker compose logs -f

# Verificar containers ativos
docker compose ps

# Parar os containers mantendo os dados do banco
docker compose down

# Parar e apagar containers + volumes (zera o banco de dados)
docker compose down -v
```

---

## 6. Fluxo recomendado antes de um commit

```powershell
# 1) Validação rápida sem Docker
mvn clean test "-Dtest=!*IntegrationTest,!ContextIntegrationManualTest"

# 2) Validação completa com Docker (garanta que o Docker Desktop esteja aberto)
docker info
mvn clean test

# 3) Conferir empacotamento final
mvn clean package -DskipTests

# 4) Revisar alterações
git status
git diff
```

---

## 7. Cola rápida

| O que você quer fazer | Comando |
|---|---|
| Rodar só a aplicação | `mvn spring-boot:run` |
| Rodar testes **sem Docker** + subir aplicação | `mvn test "-Dtest=!*IntegrationTest,!ContextIntegrationManualTest" spring-boot:run` |
| Rodar **todos** os testes (com Docker) + subir aplicação | `mvn test spring-boot:run` |
| Rodar todos os testes **sem Docker** | `mvn test "-Dtest=!*IntegrationTest,!ContextIntegrationManualTest"` |
| Rodar todos os testes **com Docker** | `mvn test` |
| Rodar **só** os testes de integração (Docker) | `mvn test "-Dtest=*IntegrationTest,ContextIntegrationManualTest"` |
| Rodar **uma classe** específica | `mvn test "-Dtest=PersonDTOV2Test"` |
| Rodar **um método** específico | `mvn test "-Dtest=PersonDTOV2Test#equals_whenBothIdsAreNull_returnsFalse"` |
| Rodar **várias classes** | `mvn test "-Dtest=PersonDTOV2Test,PersonServiceV2Test"` |
| Limpar e gerar `.jar` sem testes | `mvn clean package -DskipTests` |