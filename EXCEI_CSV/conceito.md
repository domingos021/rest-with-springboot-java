# 📊 Importação e Exportação de Planilhas (Excel e CSV) com Java + Spring Boot

> **Guia completo, didático e prático** — do conceito ao código pronto para o projeto.
> Stack: **Java 17+**, **Spring Boot 3.x**, **Maven**, **Apache POI** (Excel), **OpenCSV** (CSV), **JPA/PostgreSQL**.

---

## 📑 Sumário

1. [Conceitos fundamentais](#1-conceitos-fundamentais)
2. [Escolhendo as bibliotecas](#2-escolhendo-as-bibliotecas)
3. [Visão geral da arquitetura](#3-visão-geral-da-arquitetura)
4. [Dependências Maven (`pom.xml`)](#4-dependências-maven-pomxml)
5. [Configurações (`application.properties`)](#5-configurações-applicationproperties)
6. [Estrutura de pacotes](#6-estrutura-de-pacotes)
7. [Camada de domínio: entidade e repository](#7-camada-de-domínio-entidade-e-repository)
8. [Classes de apoio (DTOs, enum de colunas, exceções)](#8-classes-de-apoio)
9. [Validação do arquivo enviado](#9-validação-do-arquivo-enviado)
10. [Importação de CSV](#10-importação-de-csv)
11. [Importação de Excel (.xlsx)](#11-importação-de-excel-xlsx)
12. [Validação e conversão das linhas](#12-validação-e-conversão-das-linhas)
13. [Service de importação (orquestrador)](#13-service-de-importação)
14. [Exportação de CSV](#14-exportação-de-csv)
15. [Exportação de Excel (.xlsx)](#15-exportação-de-excel-xlsx)
16. [Controller](#16-controller)
17. [Tratamento de erros](#17-tratamento-de-erros)
18. [Segurança](#18-segurança)
19. [Performance e arquivos grandes](#19-performance-e-arquivos-grandes)
20. [Testes](#20-testes)
21. [Testando manualmente (curl / Postman)](#21-testando-manualmente)
22. [Problemas comuns (troubleshooting)](#22-problemas-comuns)
23. [Desafios para praticar](#23-desafios-para-praticar)
24. [Glossário](#24-glossário)

---

## 1. Conceitos fundamentais

### 1.1 O que é importação e exportação?

| Termo | O que significa | Exemplo |
|---|---|---|
| **Importação** | Ler um arquivo enviado pelo usuário e **gravar os dados no sistema** | Cadastrar 500 pessoas de uma vez subindo uma planilha |
| **Exportação** | **Gerar um arquivo** a partir dos dados do sistema para o usuário baixar | Baixar a lista de pessoas em `.xlsx` |

### 1.2 CSV × XLSX × XLS

| Formato | O que é de verdade | Vantagens | Desvantagens |
|---|---|---|---|
| **CSV** | **Texto puro**: uma linha por registro, colunas separadas por `,` ou `;` | Leve, simples, universal, rápido | Sem formatação, sem tipos (tudo é texto), problemas de *encoding* e separador |
| **XLSX** | Um **arquivo ZIP** contendo vários XMLs (formato OOXML, Excel 2007+) | Tipos (data, número), estilos, várias abas, fórmulas | Mais pesado e mais complexo de ler/gravar |
| **XLS** | Formato binário antigo (Excel 97-2003) | Compatibilidade com sistemas legados | Obsoleto, limite de 65.536 linhas |

> 💡 **Curiosidade:** renomeie um `.xlsx` para `.zip` e abra — você verá as pastas `xl/worksheets/sheet1.xml`. Por isso a segurança contra *zip bombs* importa (seção 18).

### 1.3 Como um CSV é por dentro

```csv
Nome;Sobrenome;E-mail;Data de Nascimento;Salário
Ana;Silva;ana@exemplo.com;15/03/1990;5.000,50
Bruno;"Souza; Jr";bruno@exemplo.com;02/11/1985;3.200,00
```

Regras que **todo** CSV segue (RFC 4180):

- A **1ª linha** normalmente é o **cabeçalho**.
- Campos que contêm o separador, aspas ou quebra de linha vão **entre aspas** (`"Souza; Jr"`).
- Aspas dentro de um campo são **duplicadas** (`"Ele disse ""oi"""`).

### 1.4 As 3 armadilhas clássicas do CSV no Brasil 🇧🇷

1. **Separador:** o Excel em português usa **ponto e vírgula `;`** (porque a vírgula é o separador decimal). Em inglês usa `,`.
2. **Encoding:** o Excel salva "CSV" em **Windows-1252** (ANSI), não UTF-8 → `João` vira `Jo�o`. A opção correta é *"CSV UTF-8 (delimitado por vírgulas)"*.
3. **Formato de números e datas:** `1.500,50` (BR) × `1500.50` (US); `15/03/1990` × `1990-03-15`.

> ✅ **Nosso código resolve as três:** detecta o separador, tenta UTF-8 e cai para Windows-1252, e aceita vários formatos de data/número.

### 1.5 O fluxo de uma importação profissional

```
Upload → Valida arquivo → Lê linhas (cruas) → Valida/Converte cada linha
      → Junta os erros → (sem erros?) → Salva no banco → Devolve relatório
```

Dois estilos de política de erro:

| Política | Comportamento | Quando usar |
|---|---|---|
| **Tudo ou nada** (usaremos esta) | Se **uma** linha tem erro, **nada** é gravado | Dados que precisam de consistência |
| **Parcial** | Grava as válidas e reporta as inválidas | Cargas grandes e tolerantes a falha |

---

## 2. Escolhendo as bibliotecas

| Biblioteca | Para quê | Observação |
|---|---|---|
| **Apache POI** (`poi-ooxml`) | Ler/gravar `.xlsx` (e `.xls`) | Padrão do mercado Java; é a que usaremos |
| **OpenCSV** | Ler/gravar CSV | API simples, trata aspas e separadores |
| Apache Commons CSV | Alternativa ao OpenCSV | Também excelente |
| FastExcel / EasyExcel | Excel muito grande com pouca memória | Opcional (seção 19) |

---

## 3. Visão geral da arquitetura

```
                        ┌─────────────────────────┐
  POST /import  ──────► │  Controller             │
  (multipart)           └───────────┬─────────────┘
                                    ▼
                        ┌─────────────────────────┐
                        │ PersonImportService     │  ◄── orquestra tudo
                        └───┬─────────┬───────────┘
              valida arquivo│         │ lê (CSV ou XLSX)
                            ▼         ▼
              SpreadsheetFileValidator   CsvSpreadsheetReader / ExcelSpreadsheetReader
                                              │ devolve List<RawRow> (textos crus)
                                              ▼
                                       PersonRowValidator  (converte + valida)
                                              ▼
                                       PersonRepository (saveAll)

  GET /export/csv|xlsx ─► Controller ─► CsvPersonWriter / ExcelPersonWriter
                                              ▲
                                    PersonExportDataProvider (lê o banco em páginas)
```

**Princípios aplicados (SOLID):**

- **Responsabilidade única:** ler ≠ validar ≠ salvar ≠ exportar. Cada um é uma classe.
- **Fonte única de verdade:** o enum `PersonColumn` define os cabeçalhos para importar **e** exportar. Se mudar uma coluna, muda em um lugar só.
- **Ler "cru", validar depois:** o leitor só entrega **texto**. Assim a validação é toda feita num lugar e o relatório de erros diz **linha e coluna** exatas.

---

## 4. Dependências Maven (`pom.xml`)

```xml
<properties>
    <java.version>17</java.version>
    <!-- Versões de referência: confira as mais recentes em https://mvnrepository.com -->
    <poi.version>5.4.1</poi.version>
    <opencsv.version>5.10</opencsv.version>
</properties>

<dependencies>

    <!-- Web: controllers REST e upload multipart -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-web</artifactId>
    </dependency>

    <!-- JPA + driver do banco (você já tem no projeto) -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-data-jpa</artifactId>
    </dependency>
    <dependency>
        <groupId>org.postgresql</groupId>
        <artifactId>postgresql</artifactId>
        <scope>runtime</scope>
    </dependency>

    <!-- ⭐ Apache POI: ler/gravar Excel (.xlsx). Já traz o suporte a .xls (poi) por transitividade -->
    <dependency>
        <groupId>org.apache.poi</groupId>
        <artifactId>poi-ooxml</artifactId>
        <version>${poi.version}</version>
    </dependency>

    <!-- ⭐ OpenCSV: ler/gravar CSV -->
    <dependency>
        <groupId>com.opencsv</groupId>
        <artifactId>opencsv</artifactId>
        <version>${opencsv.version}</version>
    </dependency>

    <!-- Testes -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-test</artifactId>
        <scope>test</scope>
    </dependency>

</dependencies>
```

### 📝 Notas sobre as dependências

- O `poi-ooxml` já puxa `poi`, `xmlbeans`, `commons-compress`, `log4j-api` etc. **Não adicione manualmente** (evita conflito de versões).
- O Spring Boot **não gerencia** a versão do POI nem do OpenCSV → **você precisa informar `<version>`**.
- Se aparecer `NoClassDefFoundError: org/apache/logging/log4j/LogManager`, verifique se o `log4j-api` está no classpath (`mvn dependency:tree`).
- Para listar conflitos: `mvn dependency:tree -Dincludes=org.apache.poi`.

**Opcional — leitura de Excel gigante com pouca memória (seção 19):**

```xml
<dependency>
    <groupId>com.github.pjfanning</groupId>
    <artifactId>excel-streaming-reader</artifactId>
    <version>5.0.2</version> <!-- confira a versão atual -->
</dependency>
```

---

## 5. Configurações (`application.properties`)

```properties
# ===== Limites do módulo de importação =====
# Tamanho máximo do arquivo de importação (validado manualmente no código)
app.import.max-size=5MB
# Máximo de linhas de dados por importação (protege memória e banco)
app.import.max-rows=5000

# ===== Hibernate: inserts em lote (muito mais rápido no saveAll) =====
spring.jpa.properties.hibernate.jdbc.batch_size=50
spring.jpa.properties.hibernate.order_inserts=true
```

> ⚠️ **Atenção ao limite global de upload.** Se você já configurou
> `spring.servlet.multipart.max-file-size=200MB` (por exemplo, para upload de arquivos),
> esse limite vale para **todos** os endpoints multipart. Por isso o nosso validador
> confere `app.import.max-size` **por conta própria** — o limite global não é suficiente.

> ⚠️ **Batch e `IDENTITY`:** o Hibernate **desativa** o batch de inserts quando o ID é
> `GenerationType.IDENTITY`. Para ganhar performance em cargas grandes, use `SEQUENCE`
> (veja a nota na seção 7).

---

## 6. Estrutura de pacotes

```
src/main/java/br/com/seuprojeto/
└── importexport/
    ├── controller/
    │   └── PersonImportExportController.java
    ├── dto/
    │   ├── RawRow.java
    │   ├── PersonExportRow.java
    │   ├── ImportErrorDTO.java
    │   └── ImportResultDTO.java
    ├── exception/
    │   ├── InvalidFileException.java
    │   └── ImportExportExceptionHandler.java
    ├── model/
    │   ├── PersonColumn.java
    │   └── SpreadsheetFormat.java
    ├── reader/
    │   ├── SpreadsheetReader.java
    │   ├── HeaderMapper.java
    │   ├── CsvSpreadsheetReader.java
    │   └── ExcelSpreadsheetReader.java
    ├── writer/
    │   ├── CsvSanitizer.java
    │   ├── PersonExportDataProvider.java
    │   ├── CsvPersonWriter.java
    │   └── ExcelPersonWriter.java
    ├── validation/
    │   ├── SpreadsheetFileValidator.java
    │   └── PersonRowValidator.java
    └── service/
        └── PersonImportService.java
```

> Troque `br.com.seuprojeto` pelo pacote base do seu projeto.

---

## 7. Camada de domínio: entidade e repository

> Usamos uma `Person` **simplificada** para o exemplo. Adapte os campos à sua entidade real.

```java
package br.com.seuprojeto.importexport.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "person")
public class Person {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "person_seq")
    @SequenceGenerator(name = "person_seq", sequenceName = "person_seq", allocationSize = 50)
    private Long id;

    @Column(name = "first_name", nullable = false, length = 80)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 80)
    private String lastName;

    @Column(nullable = false, unique = true, length = 150)
    private String email;

    @Column(name = "birth_date", nullable = false)
    private LocalDate birthDate;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal salary;

    // ===== getters e setters =====
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public LocalDate getBirthDate() { return birthDate; }
    public void setBirthDate(LocalDate birthDate) { this.birthDate = birthDate; }
    public BigDecimal getSalary() { return salary; }
    public void setSalary(BigDecimal salary) { this.salary = salary; }
}
```

```java
package br.com.seuprojeto.importexport.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface PersonRepository extends JpaRepository<Person, Long> {

    // Devolve (em minúsculas) quais e-mails da lista JÁ existem no banco.
    // Uma única consulta para checar todo o arquivo, em vez de uma por linha.
    @Query("select lower(p.email) from Person p where lower(p.email) in :emails")
    List<String> findExistingEmails(@Param("emails") Collection<String> emails);
}
```

> 📌 Com `allocationSize = 50`, o banco precisa ter a sequence com `INCREMENT BY 50`
> (via migration Flyway). Se preferir não mexer agora, deixe `IDENTITY` — só perde o batch.

---

## 8. Classes de apoio

### 8.1 `PersonColumn` — a fonte única de verdade das colunas

```java
package br.com.seuprojeto.importexport.model;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Define as colunas da planilha de pessoas.
 * É usado tanto na IMPORTAÇÃO (para achar a coluna pelo cabeçalho)
 * quanto na EXPORTAÇÃO (para escrever o cabeçalho). Mudou aqui, mudou nos dois.
 */
public enum PersonColumn {

    FIRST_NAME("Nome"),
    LAST_NAME("Sobrenome"),
    EMAIL("E-mail"),
    BIRTH_DATE("Data de Nascimento"),
    SALARY("Salário");

    private final String header;

    PersonColumn(String header) {
        this.header = header;
    }

    public String getHeader() {
        return header;
    }

    /**
     * Normaliza um texto para comparação tolerante:
     * remove BOM, espaços, acentos e diferença entre maiúsculas/minúsculas.
     * "  Salário " e "salario" passam a ser iguais.
     */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String s = text.replace("﻿", "").trim().toLowerCase(Locale.ROOT);
        s = Normalizer.normalize(s, Normalizer.Form.NFD);
        return s.replaceAll("\\p{M}", "");
    }

    /** Descobre qual coluna corresponde a um texto de cabeçalho (ou null se não reconhecer). */
    public static PersonColumn fromHeader(String headerText) {
        String wanted = normalize(headerText);
        PersonColumn[] all = values();
        for (int i = 0; i < all.length; i++) {
            if (normalize(all[i].header).equals(wanted)) {
                return all[i];
            }
        }
        return null;
    }
}
```

### 8.2 `SpreadsheetFormat`

```java
package br.com.seuprojeto.importexport.model;

public enum SpreadsheetFormat {
    CSV,
    XLSX
}
```

### 8.3 DTOs (records)

```java
package br.com.seuprojeto.importexport.dto;

import br.com.seuprojeto.importexport.model.PersonColumn;
import java.util.Map;

/** Uma linha "crua" lida da planilha: só texto, sem nenhuma validação ainda. */
public record RawRow(int rowNumber, Map<PersonColumn, String> values) { }
```

```java
package br.com.seuprojeto.importexport.dto;

/** Um erro encontrado: em qual linha, em qual coluna e qual o problema. */
public record ImportErrorDTO(int row, String column, String message) { }
```

```java
package br.com.seuprojeto.importexport.dto;

import java.util.List;

/** Relatório devolvido ao usuário após a importação. */
public record ImportResultDTO(int totalRows, int imported, List<ImportErrorDTO> errors) { }
```

```java
package br.com.seuprojeto.importexport.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Dados de uma pessoa já prontos para serem escritos na planilha. */
public record PersonExportRow(
        String firstName,
        String lastName,
        String email,
        LocalDate birthDate,
        BigDecimal salary) { }
```

### 8.4 Exceção de domínio

```java
package br.com.seuprojeto.importexport.exception;

/** Arquivo inválido (formato, tamanho, colunas ausentes...). Vira HTTP 400. */
public class InvalidFileException extends RuntimeException {

    public InvalidFileException(String message) {
        super(message);
    }

    public InvalidFileException(String message, Throwable cause) {
        super(message, cause);
    }
}
```

---

## 9. Validação do arquivo enviado

**Nunca confie em `Content-Type` nem só na extensão** — ambos são enviados pelo cliente e podem mentir.
Conferimos: arquivo vazio, tamanho, extensão **e** os primeiros bytes ("magic bytes").

| Formato | Assinatura (primeiros bytes) |
|---|---|
| `.xlsx` | `50 4B 03 04` (`PK..` = ZIP) |
| `.csv` | Texto: **não** deve ter byte `0x00` |

```java
package br.com.seuprojeto.importexport.validation;

import br.com.seuprojeto.importexport.exception.InvalidFileException;
import br.com.seuprojeto.importexport.model.SpreadsheetFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Locale;

@Component
public class SpreadsheetFileValidator {

    private static final byte[] ZIP_MAGIC = {0x50, 0x4B, 0x03, 0x04};

    private final DataSize maxSize;

    public SpreadsheetFileValidator(@Value("${app.import.max-size:5MB}") DataSize maxSize) {
        this.maxSize = maxSize;
    }

    public SpreadsheetFormat validate(MultipartFile file) {

        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("Nenhum arquivo foi enviado.");
        }

        if (file.getSize() > maxSize.toBytes()) {
            throw new InvalidFileException(
                    "Arquivo maior que o limite de " + maxSize.toMegabytes() + " MB.");
        }

        String name = file.getOriginalFilename() == null
                ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);

        if (name.endsWith(".xlsx")) {
            checkZipSignature(file);
            return SpreadsheetFormat.XLSX;
        }

        if (name.endsWith(".csv")) {
            checkLooksLikeText(file);
            return SpreadsheetFormat.CSV;
        }

        throw new InvalidFileException("Formato não suportado. Envie um arquivo .xlsx ou .csv.");
    }

    private void checkZipSignature(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            byte[] head = in.readNBytes(ZIP_MAGIC.length);
            if (!Arrays.equals(head, ZIP_MAGIC)) {
                throw new InvalidFileException("O conteúdo não é um arquivo .xlsx válido.");
            }
        } catch (IOException e) {
            throw new InvalidFileException("Não foi possível ler o arquivo enviado.", e);
        }
    }

    private void checkLooksLikeText(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            byte[] sample = in.readNBytes(1024);
            for (int i = 0; i < sample.length; i++) {
                if (sample[i] == 0) { // byte nulo = arquivo binário disfarçado de .csv
                    throw new InvalidFileException("O conteúdo não parece ser um CSV de texto.");
                }
            }
        } catch (IOException e) {
            throw new InvalidFileException("Não foi possível ler o arquivo enviado.", e);
        }
    }
}
```

---

## 10. Importação de CSV

### 10.1 Contrato comum dos leitores

```java
package br.com.seuprojeto.importexport.reader;

import br.com.seuprojeto.importexport.dto.RawRow;
import java.io.InputStream;
import java.util.List;

public interface SpreadsheetReader {

    /** Lê o arquivo e devolve as linhas de dados (sem o cabeçalho), como texto cru. */
    List<RawRow> read(InputStream in);
}
```

### 10.2 `HeaderMapper` — descobre em qual posição está cada coluna

> Isso permite que o usuário **troque a ordem das colunas** na planilha sem quebrar a importação.

```java
package br.com.seuprojeto.importexport.reader;

import br.com.seuprojeto.importexport.exception.InvalidFileException;
import br.com.seuprojeto.importexport.model.PersonColumn;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class HeaderMapper {

    private HeaderMapper() { }

    /** Ex.: ["E-mail","Nome",...] → {EMAIL=0, FIRST_NAME=1, ...} */
    public static Map<PersonColumn, Integer> map(List<String> headerCells) {

        Map<PersonColumn, Integer> positions = new EnumMap<>(PersonColumn.class);

        for (int i = 0; i < headerCells.size(); i++) {
            PersonColumn column = PersonColumn.fromHeader(headerCells.get(i));
            if (column != null && !positions.containsKey(column)) {
                positions.put(column, i);
            }
        }

        List<String> missing = new ArrayList<>();
        PersonColumn[] all = PersonColumn.values();
        for (int i = 0; i < all.length; i++) {
            if (!positions.containsKey(all[i])) {
                missing.add(all[i].getHeader());
            }
        }

        if (!missing.isEmpty()) {
            throw new InvalidFileException(
                    "Colunas obrigatórias ausentes: " + String.join(", ", missing));
        }

        return positions;
    }
}
```

### 10.3 `CsvSpreadsheetReader`

O que ele faz, em ordem:

1. Lê todos os bytes e **decodifica** (tenta UTF-8 estrito; se falhar, Windows-1252).
2. Remove o **BOM** (marca invisível `﻿` que o Excel coloca no início).
3. **Detecta o separador** (`;` ou `,`) olhando o cabeçalho.
4. Lê com OpenCSV, ignora linhas vazias e monta as `RawRow`.

```java
package br.com.seuprojeto.importexport.reader;

import br.com.seuprojeto.importexport.dto.RawRow;
import br.com.seuprojeto.importexport.exception.InvalidFileException;
import br.com.seuprojeto.importexport.model.PersonColumn;
import com.opencsv.CSVParser;
import com.opencsv.CSVParserBuilder;
import com.opencsv.CSVReader;
import com.opencsv.CSVReaderBuilder;
import com.opencsv.exceptions.CsvValidationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class CsvSpreadsheetReader implements SpreadsheetReader {

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    private final int maxRows;

    public CsvSpreadsheetReader(@Value("${app.import.max-rows:5000}") int maxRows) {
        this.maxRows = maxRows;
    }

    @Override
    public List<RawRow> read(InputStream in) {

        try {
            String text = decode(in.readAllBytes());

            if (text.startsWith("﻿")) {      // remove o BOM
                text = text.substring(1);
            }

            char separator = detectSeparator(text);

            CSVParser parser = new CSVParserBuilder()
                    .withSeparator(separator)
                    .withQuoteChar('"')
                    .build();

            try (CSVReader reader = new CSVReaderBuilder(new StringReader(text))
                    .withCSVParser(parser)
                    .build()) {

                String[] headerLine = reader.readNext();
                if (headerLine == null) {
                    throw new InvalidFileException("O arquivo CSV está vazio.");
                }

                Map<PersonColumn, Integer> positions = HeaderMapper.map(Arrays.asList(headerLine));
                PersonColumn[] columns = PersonColumn.values();

                List<RawRow> rows = new ArrayList<>();
                String[] line;

                while ((line = reader.readNext()) != null) {

                    if (isBlankLine(line)) {
                        continue; // ignora linhas vazias
                    }

                    if (rows.size() >= maxRows) {
                        throw new InvalidFileException(
                                "O arquivo excede o limite de " + maxRows + " linhas.");
                    }

                    Map<PersonColumn, String> values = new EnumMap<>(PersonColumn.class);
                    for (int i = 0; i < columns.length; i++) {
                        Integer position = positions.get(columns[i]);
                        String value = (position != null && position < line.length)
                                ? line[position].trim() : "";
                        values.put(columns[i], value);
                    }

                    // getLinesRead() = nº da linha no arquivo (o cabeçalho é a linha 1)
                    rows.add(new RawRow((int) reader.getLinesRead(), values));
                }

                return rows;
            }

        } catch (IOException | CsvValidationException e) {
            throw new InvalidFileException("Não foi possível ler o CSV: " + e.getMessage(), e);
        }
    }

    /** Tenta UTF-8 estrito. Se houver bytes inválidos, assume Windows-1252 (CSV "ANSI" do Excel). */
    private String decode(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, WINDOWS_1252);
        }
    }

    /** Conta ';' e ',' na primeira linha: quem aparecer mais vence. */
    private char detectSeparator(String text) {
        int end = text.indexOf('\n');
        String firstLine = end < 0 ? text : text.substring(0, end);

        int semicolons = 0;
        int commas = 0;
        for (int i = 0; i < firstLine.length(); i++) {
            if (firstLine.charAt(i) == ';') semicolons++;
            if (firstLine.charAt(i) == ',') commas++;
        }
        return semicolons > commas ? ';' : ',';
    }

    private boolean isBlankLine(String[] line) {
        for (int i = 0; i < line.length; i++) {
            if (line[i] != null && !line[i].isBlank()) {
                return false;
            }
        }
        return true;
    }
}
```

### 10.4 (Extra) Alternativa: mapeamento por anotações do OpenCSV

O OpenCSV também mapeia direto para um *bean* com anotações. Bom para CSVs simples e "bem comportados":

```java
public class PersonCsvBean {                       // precisa de construtor vazio + setters (records não servem)
    @CsvBindByName(column = "Nome")        private String firstName;
    @CsvBindByName(column = "Sobrenome")   private String lastName;
    @CsvBindByName(column = "E-mail")      private String email;
    @CsvDate("dd/MM/yyyy")
    @CsvBindByName(column = "Data de Nascimento") private LocalDate birthDate;
    // getters e setters...
}

List<PersonCsvBean> beans = new CsvToBeanBuilder<PersonCsvBean>(reader)
        .withType(PersonCsvBean.class)
        .withSeparator(';')
        .withThrowExceptions(false)   // não aborta no 1º erro
        .build()
        .parse();
```

> Por que **não** usamos no código principal? Porque, ao converter direto para `LocalDate`/`BigDecimal`,
> um erro de formato aborta tudo e perdemos o **número da linha e coluna** do erro.
> Ler como texto e converter depois nos dá um relatório de erros muito melhor.

---

## 11. Importação de Excel (.xlsx)

### 11.1 Conceitos do Apache POI

| Classe/Interface | Representa |
|---|---|
| `Workbook` | O arquivo inteiro (`XSSFWorkbook` = .xlsx, `HSSFWorkbook` = .xls) |
| `Sheet` | Uma aba |
| `Row` | Uma linha (índice começa em **0**) |
| `Cell` | Uma célula (índice começa em **0**) |
| `WorkbookFactory.create(...)` | Abre .xls ou .xlsx **detectando o tipo sozinho** |
| `CellType` | `STRING`, `NUMERIC`, `BOOLEAN`, `FORMULA`, `BLANK`, `ERROR` |

> ⚠️ **No Excel, data é número!** Uma data é guardada como número (dias desde 1900) com um *formato* de data.
> Por isso usamos `DateUtil.isCellDateFormatted(cell)` para distinguir data de número comum.

### 11.2 `ExcelSpreadsheetReader`

```java
package br.com.seuprojeto.importexport.reader;

import br.com.seuprojeto.importexport.dto.RawRow;
import br.com.seuprojeto.importexport.exception.InvalidFileException;
import br.com.seuprojeto.importexport.model.PersonColumn;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class ExcelSpreadsheetReader implements SpreadsheetReader {

    private final int maxRows;

    public ExcelSpreadsheetReader(@Value("${app.import.max-rows:5000}") int maxRows) {
        this.maxRows = maxRows;
    }

    @Override
    public List<RawRow> read(InputStream in) {

        // try-with-resources FECHA o workbook (libera memória e arquivos temporários)
        try (Workbook workbook = WorkbookFactory.create(in)) {

            Sheet sheet = workbook.getSheetAt(0);          // usamos apenas a 1ª aba

            if (sheet.getLastRowNum() > maxRows) {         // trava ANTES de processar
                throw new InvalidFileException(
                        "A planilha excede o limite de " + maxRows + " linhas.");
            }

            Row headerRow = sheet.getRow(sheet.getFirstRowNum());
            if (headerRow == null || headerRow.getLastCellNum() < 0) {
                throw new InvalidFileException("A planilha está vazia ou sem cabeçalho.");
            }

            // 1) Lê os textos do cabeçalho
            List<String> headerCells = new ArrayList<>();
            for (int c = 0; c < headerRow.getLastCellNum(); c++) {
                headerCells.add(cellToString(headerRow.getCell(c)));
            }
            Map<PersonColumn, Integer> positions = HeaderMapper.map(headerCells);
            PersonColumn[] columns = PersonColumn.values();

            // 2) Lê as linhas de dados
            List<RawRow> rows = new ArrayList<>();
            for (int r = sheet.getFirstRowNum() + 1; r <= sheet.getLastRowNum(); r++) {

                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;                              // linha totalmente vazia
                }

                Map<PersonColumn, String> values = new EnumMap<>(PersonColumn.class);
                boolean allBlank = true;

                for (int i = 0; i < columns.length; i++) {
                    int position = positions.get(columns[i]);
                    String value = cellToString(row.getCell(position));
                    if (!value.isBlank()) {
                        allBlank = false;
                    }
                    values.put(columns[i], value);
                }

                if (!allBlank) {
                    rows.add(new RawRow(r + 1, values));   // r+1 = número da linha como o Excel mostra
                }
            }
            return rows;

        } catch (IOException e) {
            throw new InvalidFileException("Não foi possível ler a planilha: " + e.getMessage(), e);
        } catch (RuntimeException e) {
            if (e instanceof InvalidFileException) {
                throw e;
            }
            // POI lança várias exceções de runtime para arquivos corrompidos
            throw new InvalidFileException("Planilha inválida ou corrompida.", e);
        }
    }

    /**
     * Converte QUALQUER célula para texto padronizado:
     *  - datas   → "yyyy-MM-dd" (ISO)
     *  - números → texto simples sem notação científica
     *  - fórmula → usa o valor já calculado e salvo pelo Excel
     */
    private String cellToString(Cell cell) {

        if (cell == null) {
            return "";
        }

        CellType type = cell.getCellType();
        if (type == CellType.FORMULA) {
            type = cell.getCachedFormulaResultType();
        }

        switch (type) {
            case STRING:
                return cell.getStringCellValue().trim();

            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    return cell.getLocalDateTimeCellValue().toLocalDate().toString();
                }
                return BigDecimal.valueOf(cell.getNumericCellValue())
                        .stripTrailingZeros()
                        .toPlainString();

            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());

            default:                                       // BLANK, ERROR...
                return "";
        }
    }
}
```

> 💡 **Fórmulas:** `getCachedFormulaResultType()` usa o resultado que o Excel já gravou no arquivo.
> Se a planilha foi gerada por código (sem cálculo), use `FormulaEvaluator`:
> `wb.getCreationHelper().createFormulaEvaluator().evaluateFormulaCell(cell)`.

---

## 12. Validação e conversão das linhas

Aqui **todo texto vira tipo Java** (`LocalDate`, `BigDecimal`) e as regras de negócio são checadas.
Cada problema vira um `ImportErrorDTO` com **linha** e **coluna**.

```java
package br.com.seuprojeto.importexport.validation;

import br.com.seuprojeto.importexport.domain.Person;
import br.com.seuprojeto.importexport.dto.ImportErrorDTO;
import br.com.seuprojeto.importexport.dto.RawRow;
import br.com.seuprojeto.importexport.model.PersonColumn;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.regex.Pattern;

@Component
public class PersonRowValidator {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    // STRICT + "uuuu": rejeita 31/02/2020 em vez de "corrigir" para 02/03
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ISO_LOCAL_DATE);

    /**
     * Converte e valida uma linha.
     * @return a Person pronta, ou null se houve erro (que foi adicionado em 'errors').
     */
    public Person validate(RawRow row, List<ImportErrorDTO> errors) {

        int errorsBefore = errors.size();
        int n = row.rowNumber();

        String firstName = row.values().get(PersonColumn.FIRST_NAME);
        String lastName  = row.values().get(PersonColumn.LAST_NAME);
        String email     = row.values().get(PersonColumn.EMAIL);
        String birthText = row.values().get(PersonColumn.BIRTH_DATE);
        String salaryText = row.values().get(PersonColumn.SALARY);

        checkName(n, PersonColumn.FIRST_NAME, firstName, errors);
        checkName(n, PersonColumn.LAST_NAME, lastName, errors);

        if (email.isBlank()) {
            errors.add(error(n, PersonColumn.EMAIL, "Campo obrigatório."));
        } else if (email.length() > 150 || !EMAIL_PATTERN.matcher(email).matches()) {
            errors.add(error(n, PersonColumn.EMAIL, "E-mail inválido."));
        }

        LocalDate birthDate = null;
        if (birthText.isBlank()) {
            errors.add(error(n, PersonColumn.BIRTH_DATE, "Campo obrigatório."));
        } else {
            birthDate = parseDate(birthText);
            if (birthDate == null) {
                errors.add(error(n, PersonColumn.BIRTH_DATE,
                        "Data inválida: '" + birthText + "'. Use dd/MM/aaaa."));
            } else if (birthDate.isAfter(LocalDate.now())) {
                errors.add(error(n, PersonColumn.BIRTH_DATE, "A data não pode estar no futuro."));
            }
        }

        BigDecimal salary = null;
        if (salaryText.isBlank()) {
            errors.add(error(n, PersonColumn.SALARY, "Campo obrigatório."));
        } else {
            salary = parseMoney(salaryText);
            if (salary == null) {
                errors.add(error(n, PersonColumn.SALARY, "Valor inválido: '" + salaryText + "'."));
            } else if (salary.signum() < 0) {
                errors.add(error(n, PersonColumn.SALARY, "O salário não pode ser negativo."));
            }
        }

        if (errors.size() > errorsBefore) {
            return null;
        }

        Person person = new Person();
        person.setFirstName(firstName);
        person.setLastName(lastName);
        person.setEmail(email);
        person.setBirthDate(birthDate);
        person.setSalary(salary);
        return person;
    }

    private void checkName(int row, PersonColumn column, String value, List<ImportErrorDTO> errors) {
        if (value.isBlank()) {
            errors.add(error(row, column, "Campo obrigatório."));
        } else if (value.length() > 80) {
            errors.add(error(row, column, "Máximo de 80 caracteres."));
        }
    }

    /** Aceita dd/MM/aaaa e aaaa-MM-dd. Devolve null se nenhum formato servir. */
    private LocalDate parseDate(String text) {
        for (int i = 0; i < DATE_FORMATS.size(); i++) {
            try {
                return LocalDate.parse(text, DATE_FORMATS.get(i));
            } catch (DateTimeParseException ignored) {
                // tenta o próximo formato
            }
        }
        return null;
    }

    /**
     * Aceita: "1500", "1500.50", "1500,50", "1.500,50", "R$ 1.500,50".
     * Regra: se tem vírgula, ela é o decimal e o ponto é milhar.
     * (Limitação conhecida: "1.500" sem vírgula é lido como 1,5 — documente isso ao usuário.)
     */
    private BigDecimal parseMoney(String text) {
        try {
            String s = text.replace("R$", "").replace(" ", "").replace(" ", "").trim();
            if (s.contains(",")) {
                s = s.replace(".", "").replace(",", ".");
            }
            return new BigDecimal(s).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private ImportErrorDTO error(int row, PersonColumn column, String message) {
        return new ImportErrorDTO(row, column.getHeader(), message);
    }
}
```

---

## 13. Service de importação

É o **orquestrador**. Política: **tudo ou nada** + detecção de duplicados (no arquivo **e** no banco).

```java
package br.com.seuprojeto.importexport.service;

import br.com.seuprojeto.importexport.domain.Person;
import br.com.seuprojeto.importexport.domain.PersonRepository;
import br.com.seuprojeto.importexport.dto.ImportErrorDTO;
import br.com.seuprojeto.importexport.dto.ImportResultDTO;
import br.com.seuprojeto.importexport.dto.RawRow;
import br.com.seuprojeto.importexport.exception.InvalidFileException;
import br.com.seuprojeto.importexport.model.PersonColumn;
import br.com.seuprojeto.importexport.model.SpreadsheetFormat;
import br.com.seuprojeto.importexport.reader.CsvSpreadsheetReader;
import br.com.seuprojeto.importexport.reader.ExcelSpreadsheetReader;
import br.com.seuprojeto.importexport.validation.PersonRowValidator;
import br.com.seuprojeto.importexport.validation.SpreadsheetFileValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class PersonImportService {

    /** Associa a Person validada ao número da linha de origem (para reportar duplicados). */
    private record Candidate(int rowNumber, Person person) { }

    private final SpreadsheetFileValidator fileValidator;
    private final CsvSpreadsheetReader csvReader;
    private final ExcelSpreadsheetReader excelReader;
    private final PersonRowValidator rowValidator;
    private final PersonRepository repository;

    public PersonImportService(SpreadsheetFileValidator fileValidator,
                               CsvSpreadsheetReader csvReader,
                               ExcelSpreadsheetReader excelReader,
                               PersonRowValidator rowValidator,
                               PersonRepository repository) {
        this.fileValidator = fileValidator;
        this.csvReader = csvReader;
        this.excelReader = excelReader;
        this.rowValidator = rowValidator;
        this.repository = repository;
    }

    // Se QUALQUER exceção ocorrer durante o saveAll, o rollback desfaz tudo.
    @Transactional
    public ImportResultDTO importFile(MultipartFile file) {

        // 1) Valida o arquivo e descobre o formato
        SpreadsheetFormat format = fileValidator.validate(file);

        // 2) Lê as linhas cruas
        List<RawRow> rows;
        try (InputStream in = file.getInputStream()) {
            rows = (format == SpreadsheetFormat.CSV ? csvReader : excelReader).read(in);
        } catch (IOException e) {
            throw new InvalidFileException("Não foi possível ler o arquivo enviado.", e);
        }

        if (rows.isEmpty()) {
            throw new InvalidFileException("A planilha não contém linhas de dados.");
        }

        // 3) Valida cada linha e detecta e-mails repetidos DENTRO do arquivo
        List<ImportErrorDTO> errors = new ArrayList<>();
        List<Candidate> candidates = new ArrayList<>();
        Set<String> emailsInFile = new HashSet<>();

        for (int i = 0; i < rows.size(); i++) {
            RawRow row = rows.get(i);
            Person person = rowValidator.validate(row, errors);
            if (person == null) {
                continue;
            }

            String emailKey = person.getEmail().toLowerCase(Locale.ROOT);
            if (!emailsInFile.add(emailKey)) {
                errors.add(new ImportErrorDTO(row.rowNumber(), PersonColumn.EMAIL.getHeader(),
                        "E-mail repetido dentro do arquivo."));
                continue;
            }
            candidates.add(new Candidate(row.rowNumber(), person));
        }

        // 4) Detecta e-mails que JÁ existem no banco (1 consulta só)
        if (!candidates.isEmpty()) {
            Set<String> existing = new HashSet<>(repository.findExistingEmails(emailsInFile));
            for (int i = 0; i < candidates.size(); i++) {
                Candidate candidate = candidates.get(i);
                if (existing.contains(candidate.person().getEmail().toLowerCase(Locale.ROOT))) {
                    errors.add(new ImportErrorDTO(candidate.rowNumber(), PersonColumn.EMAIL.getHeader(),
                            "E-mail já cadastrado no sistema."));
                }
            }
        }

        // 5) Tudo ou nada: com qualquer erro, não grava nada
        if (!errors.isEmpty()) {
            return new ImportResultDTO(rows.size(), 0, errors);
        }

        List<Person> toSave = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i++) {
            toSave.add(candidates.get(i).person());
        }
        repository.saveAll(toSave);

        return new ImportResultDTO(rows.size(), toSave.size(), List.of());
    }
}
```

> 📌 `@Transactional` + `saveAll` = **uma transação** para o lote inteiro.
> Com `open-in-view=false` isso continua funcionando normalmente (a transação é aberta pelo service).

---

## 14. Exportação de CSV

### 14.1 Fornecedor de dados — lê o banco **em páginas** (não carrega tudo na memória)

```java
package br.com.seuprojeto.importexport.writer;

import br.com.seuprojeto.importexport.domain.Person;
import br.com.seuprojeto.importexport.domain.PersonRepository;
import br.com.seuprojeto.importexport.dto.PersonExportRow;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Consumer;

@Component
public class PersonExportDataProvider {

    private static final int PAGE_SIZE = 500;

    private final PersonRepository repository;

    public PersonExportDataProvider(PersonRepository repository) {
        this.repository = repository;
    }

    /** Percorre TODAS as pessoas, 500 por vez, entregando cada uma ao 'consumer'. */
    public void forEachRow(Consumer<PersonExportRow> consumer) {

        int pageNumber = 0;
        Page<Person> page;

        do {
            page = repository.findAll(PageRequest.of(pageNumber, PAGE_SIZE, Sort.by("id")));
            List<Person> content = page.getContent();

            for (int i = 0; i < content.size(); i++) {
                Person p = content.get(i);
                consumer.accept(new PersonExportRow(
                        p.getFirstName(), p.getLastName(), p.getEmail(),
                        p.getBirthDate(), p.getSalary()));
            }
            pageNumber++;

        } while (page.hasNext());
    }
}
```

### 14.2 `CsvSanitizer` — proteção contra *CSV/Formula Injection*

> Se uma célula começa com `=`, `+`, `-` ou `@`, o Excel pode **executar como fórmula**
> (ex.: `=HYPERLINK("http://site-malicioso")`). Prefixamos com `'` para neutralizar.

```java
package br.com.seuprojeto.importexport.writer;

public final class CsvSanitizer {

    private CsvSanitizer() { }

    /** Use APENAS em campos de TEXTO (nomes, e-mails...), nunca em números legítimos como -5. */
    public static String sanitize(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@'
                || first == '\t' || first == '\r') {
            return "'" + value;
        }
        return value;
    }
}
```

### 14.3 `CsvPersonWriter`

```java
package br.com.seuprojeto.importexport.writer;

import br.com.seuprojeto.importexport.model.PersonColumn;
import com.opencsv.CSVWriter;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;

@Component
public class CsvPersonWriter {

    private static final DateTimeFormatter DATE_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final PersonExportDataProvider dataProvider;

    public CsvPersonWriter(PersonExportDataProvider dataProvider) {
        this.dataProvider = dataProvider;
    }

    public void write(OutputStream out) {

        try {
            // BOM UTF-8: faz o Excel reconhecer o encoding e mostrar "João" corretamente
            out.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});

            // separador ';' (padrão do Excel em português), aspas '"', fim de linha CRLF
            try (CSVWriter writer = new CSVWriter(
                    new OutputStreamWriter(out, StandardCharsets.UTF_8),
                    ';', '"', '"', "\r\n")) {

                // Cabeçalho (vem do enum — mesma fonte da importação)
                PersonColumn[] columns = PersonColumn.values();
                String[] header = new String[columns.length];
                for (int i = 0; i < columns.length; i++) {
                    header[i] = columns[i].getHeader();
                }
                writer.writeNext(header, false);   // false = só coloca aspas quando necessário

                // Linhas de dados
                dataProvider.forEachRow(row -> writer.writeNext(new String[]{
                        CsvSanitizer.sanitize(row.firstName()),
                        CsvSanitizer.sanitize(row.lastName()),
                        CsvSanitizer.sanitize(row.email()),
                        row.birthDate().format(DATE_BR),
                        formatMoney(row.salary())
                }, false));

                writer.flush();
            }

        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao gerar o CSV.", e);
        }
    }

    /** 5000.5 → "5000,50" (vírgula decimal, sem milhar: o Excel BR reconhece como número). */
    private String formatMoney(BigDecimal value) {
        return value == null ? "" : value.setScale(2).toPlainString().replace('.', ',');
    }
}
```

---

## 15. Exportação de Excel (.xlsx)

### 15.1 `XSSFWorkbook` × `SXSSFWorkbook`

| Classe | Funcionamento | Use quando |
|---|---|---|
| `XSSFWorkbook` | Mantém **tudo na memória** | Poucas linhas (< ~10 mil); precisa de `autoSizeColumn` |
| `SXSSFWorkbook` | **Streaming**: mantém só N linhas na memória e descarrega o resto em disco | Muitas linhas ✅ (usaremos) |

### 15.2 `ExcelPersonWriter`

```java
package br.com.seuprojeto.importexport.writer;

import br.com.seuprojeto.importexport.model.PersonColumn;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFCell;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class ExcelPersonWriter {

    private final PersonExportDataProvider dataProvider;

    public ExcelPersonWriter(PersonExportDataProvider dataProvider) {
        this.dataProvider = dataProvider;
    }

    public void write(OutputStream out) {

        // 100 = quantas linhas ficam na memória antes de irem para o disco
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(100)) {

            SXSSFSheet sheet = workbook.createSheet("Pessoas");

            // ===== Estilos (crie UMA vez e reutilize: o Excel limita ~64 mil estilos) =====
            Font boldFont = workbook.createFont();
            boldFont.setBold(true);

            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFont(boldFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            DataFormat format = workbook.createDataFormat();

            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(format.getFormat("dd/mm/yyyy"));

            CellStyle moneyStyle = workbook.createCellStyle();
            moneyStyle.setDataFormat(format.getFormat("#,##0.00"));

            // ===== Cabeçalho =====
            PersonColumn[] columns = PersonColumn.values();
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < columns.length; i++) {
                SXSSFCell cell = (SXSSFCell) headerRow.createCell(i);
                cell.setCellValue(columns[i].getHeader());
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(i, 22 * 256);   // largura em 1/256 de caractere
            }

            // ===== Linhas de dados =====
            AtomicInteger nextRow = new AtomicInteger(1);   // lambda exige variável "efetivamente final"

            dataProvider.forEachRow(data -> {
                Row row = sheet.createRow(nextRow.getAndIncrement());

                row.createCell(0).setCellValue(data.firstName());
                row.createCell(1).setCellValue(data.lastName());
                row.createCell(2).setCellValue(data.email());

                SXSSFCell birth = (SXSSFCell) row.createCell(3);
                birth.setCellValue(data.birthDate());               // grava como DATA de verdade
                birth.setCellStyle(dateStyle);

                SXSSFCell salary = (SXSSFCell) row.createCell(4);
                salary.setCellValue(data.salary().doubleValue());   // grava como NÚMERO de verdade
                salary.setCellStyle(moneyStyle);
            });

            // ===== Acabamento =====
            sheet.createFreezePane(0, 1);                            // congela o cabeçalho
            sheet.setAutoFilter(new CellRangeAddress(0, Math.max(0, nextRow.get() - 1), 0, columns.length - 1));

            workbook.write(out);
            workbook.dispose();   // apaga os arquivos temporários do streaming

        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao gerar o Excel.", e);
        }
    }
}
```

> 💡 **Textos no `.xlsx` não viram fórmulas** (são gravados como *string*), então o risco de injection
> é do CSV. Mesmo assim, se alguém abrir o `.xlsx` e salvar como CSV, o problema reaparece — por isso
> também sanitizamos na **importação** (defesa em profundidade, desafio 5).

> ⚠️ **`autoSizeColumn` e SXSSF:** só funciona se você chamar `sheet.trackAllColumnsForAutoSizing()` **antes**
> de escrever as linhas, e é lento. Prefira largura fixa (`setColumnWidth`) como acima.

---

## 16. Controller

```java
package br.com.seuprojeto.importexport.controller;

import br.com.seuprojeto.importexport.dto.ImportResultDTO;
import br.com.seuprojeto.importexport.service.PersonImportService;
import br.com.seuprojeto.importexport.writer.CsvPersonWriter;
import br.com.seuprojeto.importexport.writer.ExcelPersonWriter;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

@RestController
@RequestMapping("/person/v2")
public class PersonImportExportController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private static final MediaType CSV = MediaType.parseMediaType("text/csv");

    private final PersonImportService importService;
    private final CsvPersonWriter csvWriter;
    private final ExcelPersonWriter excelWriter;

    public PersonImportExportController(PersonImportService importService,
                                        CsvPersonWriter csvWriter,
                                        ExcelPersonWriter excelWriter) {
        this.importService = importService;
        this.csvWriter = csvWriter;
        this.excelWriter = excelWriter;
    }

    // ===================== IMPORTAÇÃO =====================

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportResultDTO> importPeople(@RequestParam("file") MultipartFile file) {

        ImportResultDTO result = importService.importFile(file);

        // 200 = tudo importado | 422 = arquivo entendido, mas com dados inválidos
        HttpStatus status = result.errors().isEmpty() ? HttpStatus.OK : HttpStatus.UNPROCESSABLE_ENTITY;
        return ResponseEntity.status(status).body(result);
    }

    // ===================== EXPORTAÇÃO =====================

    @GetMapping("/export/csv")
    public ResponseEntity<StreamingResponseBody> exportCsv() {
        StreamingResponseBody body = csvWriter::write;
        return download(body, CSV, "pessoas-" + LocalDate.now() + ".csv");
    }

    @GetMapping("/export/xlsx")
    public ResponseEntity<StreamingResponseBody> exportXlsx() {
        StreamingResponseBody body = excelWriter::write;
        return download(body, XLSX, "pessoas-" + LocalDate.now() + ".xlsx");
    }

    private ResponseEntity<StreamingResponseBody> download(StreamingResponseBody body,
                                                           MediaType type, String filename) {
        // Content-Disposition: attachment → o navegador BAIXA em vez de tentar exibir
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(type)
                .body(body);
    }
}
```

### Por que `StreamingResponseBody`?

Ele escreve **direto na resposta HTTP**, sem montar o arquivo inteiro na memória.

> ⚠️ **Cuidado:** o corpo executa em **outra thread**, **fora** da transação/sessão do request.
> Funciona aqui porque o `PersonExportDataProvider` chama o repository (cada chamada abre sua própria
> transação) e só lemos **campos simples** — nada de relacionamentos `LAZY`. Se precisar de `LAZY`,
> use uma consulta com `JOIN FETCH` ou uma projeção.
>
> Outro ponto: se um erro acontecer **no meio** do streaming, o status HTTP já foi enviado (200)
> e não dá para trocá-lo — o arquivo chega truncado. Para arquivos pequenos, gerar em
> `byte[]` e devolver `ResponseEntity<byte[]>` dá um tratamento de erro mais limpo.

---

## 17. Tratamento de erros

```java
package br.com.seuprojeto.importexport.exception;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ImportExportExceptionHandler {

    @ExceptionHandler(InvalidFileException.class)
    public ProblemDetail handleInvalidFile(InvalidFileException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Arquivo inválido");
        return problem;
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail handleTooLarge(MaxUploadSizeExceededException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.PAYLOAD_TOO_LARGE, "O arquivo excede o tamanho máximo permitido.");
        problem.setTitle("Arquivo muito grande");
        return problem;
    }
}
```

> Se o seu projeto **já tem** um `@RestControllerAdvice` global, mova esses dois métodos para lá em vez de criar outro.

### Mapa dos códigos HTTP

| Situação | Código |
|---|---|
| Importou tudo | **200** |
| Arquivo inválido (formato, colunas ausentes, vazio) | **400** |
| Arquivo lido, mas com dados inválidos (relatório de erros) | **422** |
| Arquivo maior que o limite | **413** |

**Exemplo de resposta 422:**

```json
{
  "totalRows": 3,
  "imported": 0,
  "errors": [
    { "row": 3, "column": "E-mail", "message": "E-mail inválido." },
    { "row": 4, "column": "Data de Nascimento", "message": "Data inválida: '31/02/1990'. Use dd/MM/aaaa." },
    { "row": 4, "column": "E-mail", "message": "E-mail já cadastrado no sistema." }
  ]
}
```

---

## 18. Segurança

Upload de arquivo é uma das superfícies de ataque mais comuns. Checklist:

| Risco | Defesa neste guia |
|---|---|
| Arquivo disfarçado (`.exe` renomeado para `.xlsx`) | Conferência de **magic bytes** (seção 9) |
| Arquivo gigante (DoS por memória) | Limite de tamanho **e** de linhas (`app.import.max-size`, `app.import.max-rows`) |
| **Zip bomb** (xlsx minúsculo que expande para GBs) | O POI já valida a taxa de compressão (`ZipSecureFile`, mínimo 0,01). **Não desligue** com `setMinInflateRatio(0)` |
| **CSV/Formula injection** | `CsvSanitizer` na exportação |
| **XXE** (XML malicioso dentro do xlsx) | O POI 5.x já protege por padrão. Mantenha a biblioteca **atualizada** |
| SQL injection | Nunca concatene valores da planilha em SQL: use JPA/parâmetros (`:emails`) |
| Path traversal (`../../x`) | Não usamos o nome original para gravar nada em disco. Se gravar, gere o nome (UUID) |
| Dados sensíveis/LGPD | Exporte só o necessário; proteja o endpoint com autenticação/autorização |
| Poluição de dados | Validação linha a linha + tudo-ou-nada + transação |

> 🔐 **Boas práticas:** mantenha `poi-ooxml` atualizado (já houve CVEs de DoS em versões antigas) e
> proteja `/import` e `/export` com permissões adequadas (ex.: só `ADMIN`).

---

## 19. Performance e arquivos grandes

| Gargalo | Solução |
|---|---|
| Ler `.xlsx` grande (`XSSFWorkbook` carrega tudo: ~50–100× o tamanho do arquivo em RAM) | Biblioteca de leitura em *streaming* (`excel-streaming-reader`) ou a API SAX do POI (`XSSFReader`) |
| Escrever `.xlsx` grande | `SXSSFWorkbook` ✅ (já usado) |
| `saveAll` lento | `hibernate.jdbc.batch_size` + `order_inserts` + ID por `SEQUENCE` |
| Persistence Context enorme | Gravar em lotes de 500–1000 e chamar `entityManager.flush()` + `clear()` a cada lote |
| Query com `IN (...)` gigante | Limite de ~32 mil parâmetros no PostgreSQL → divida a lista em blocos |
| Importação demora e o usuário espera | Processar de forma **assíncrona** (`@Async` ou fila) e devolver um `jobId` para consulta de status |

**Exemplo de gravação em lotes com limpeza do contexto:**

```java
@PersistenceContext
private EntityManager entityManager;

private void saveInBatches(List<Person> people) {
    int batchSize = 500;
    for (int start = 0; start < people.size(); start += batchSize) {
        int end = Math.min(start + batchSize, people.size());
        repository.saveAll(people.subList(start, end));
        entityManager.flush();   // envia os INSERTs ao banco
        entityManager.clear();   // libera a memória do Persistence Context
    }
}
```

---

## 20. Testes

### 20.1 Teste unitário do leitor CSV (sem Spring — rápido)

```java
package br.com.seuprojeto.importexport.reader;

import br.com.seuprojeto.importexport.dto.RawRow;
import br.com.seuprojeto.importexport.exception.InvalidFileException;
import br.com.seuprojeto.importexport.model.PersonColumn;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CsvSpreadsheetReaderTest {

    private final CsvSpreadsheetReader reader = new CsvSpreadsheetReader(100);

    private List<RawRow> read(String csv) {
        return reader.read(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    @DisplayName("Lê CSV com ';', aspas e acentos")
    void readsSemicolonCsv() {
        String csv = "Nome;Sobrenome;E-mail;Data de Nascimento;Salário\n"
                + "João;\"Souza; Jr\";joao@x.com;15/03/1990;\"5.000,50\"\n";

        List<RawRow> rows = read(csv);

        assertEquals(1, rows.size());
        assertEquals("João", rows.get(0).values().get(PersonColumn.FIRST_NAME));
        assertEquals("Souza; Jr", rows.get(0).values().get(PersonColumn.LAST_NAME));
        assertEquals("5.000,50", rows.get(0).values().get(PersonColumn.SALARY));
    }

    @Test
    @DisplayName("Aceita colunas em ordem diferente e separador ','")
    void acceptsDifferentOrderAndComma() {
        String csv = "E-mail,Nome,Sobrenome,Salário,Data de Nascimento\n"
                + "ana@x.com,Ana,Silva,100,01/01/2000\n";

        List<RawRow> rows = read(csv);

        assertEquals("Ana", rows.get(0).values().get(PersonColumn.FIRST_NAME));
        assertEquals("ana@x.com", rows.get(0).values().get(PersonColumn.EMAIL));
    }

    @Test
    @DisplayName("Ignora linhas em branco")
    void skipsBlankLines() {
        String csv = "Nome;Sobrenome;E-mail;Data de Nascimento;Salário\n\n;;;;\nAna;S;a@x.com;01/01/2000;1\n";
        assertEquals(1, read(csv).size());
    }

    @Test
    @DisplayName("Rejeita CSV sem coluna obrigatória")
    void rejectsMissingColumn() {
        String csv = "Nome;Sobrenome\nAna;Silva\n";
        InvalidFileException ex = assertThrows(InvalidFileException.class, () -> read(csv));
        assertTrue(ex.getMessage().contains("ausentes"));
    }

    @Test
    @DisplayName("Rejeita arquivo acima do limite de linhas")
    void rejectsTooManyRows() {
        CsvSpreadsheetReader small = new CsvSpreadsheetReader(1);
        String csv = "Nome;Sobrenome;E-mail;Data de Nascimento;Salário\nA;B;a@x.com;01/01/2000;1\nC;D;c@x.com;01/01/2000;1\n";
        assertThrows(InvalidFileException.class,
                () -> small.read(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8))));
    }
}
```

### 20.2 Teste do leitor Excel (gera a planilha em memória)

```java
package br.com.seuprojeto.importexport.reader;

import br.com.seuprojeto.importexport.dto.RawRow;
import br.com.seuprojeto.importexport.model.PersonColumn;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ExcelSpreadsheetReaderTest {

    @Test
    void readsTextNumberAndDateCells() throws IOException {

        byte[] file;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet();

            Row header = sheet.createRow(0);
            PersonColumn[] cols = PersonColumn.values();
            for (int i = 0; i < cols.length; i++) {
                header.createCell(i).setCellValue(cols[i].getHeader());
            }

            CellStyle dateStyle = wb.createCellStyle();
            dateStyle.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy"));

            Row data = sheet.createRow(1);
            data.createCell(0).setCellValue("Ana");
            data.createCell(1).setCellValue("Silva");
            data.createCell(2).setCellValue("ana@x.com");
            data.createCell(3).setCellValue(LocalDate.of(1990, 3, 15));
            data.getCell(3).setCellStyle(dateStyle);
            data.createCell(4).setCellValue(5000.5);

            wb.write(out);
            file = out.toByteArray();
        }

        List<RawRow> rows = new ExcelSpreadsheetReader(100).read(new ByteArrayInputStream(file));

        assertEquals(1, rows.size());
        assertEquals(2, rows.get(0).rowNumber());                       // linha 2 no Excel
        assertEquals("1990-03-15", rows.get(0).values().get(PersonColumn.BIRTH_DATE));
        assertEquals("5000.5", rows.get(0).values().get(PersonColumn.SALARY));
    }
}
```

### 20.3 Teste do validador de linhas

```java
class PersonRowValidatorTest {

    private final PersonRowValidator validator = new PersonRowValidator();

    private RawRow row(String first, String last, String email, String birth, String salary) {
        Map<PersonColumn, String> v = new EnumMap<>(PersonColumn.class);
        v.put(PersonColumn.FIRST_NAME, first);
        v.put(PersonColumn.LAST_NAME, last);
        v.put(PersonColumn.EMAIL, email);
        v.put(PersonColumn.BIRTH_DATE, birth);
        v.put(PersonColumn.SALARY, salary);
        return new RawRow(2, v);
    }

    @Test
    void convertsValidRow() {
        List<ImportErrorDTO> errors = new ArrayList<>();
        Person p = validator.validate(row("Ana", "Silva", "ana@x.com", "15/03/1990", "R$ 1.500,50"), errors);

        assertTrue(errors.isEmpty());
        assertEquals(new BigDecimal("1500.50"), p.getSalary());
        assertEquals(LocalDate.of(1990, 3, 15), p.getBirthDate());
    }

    @Test
    void reportsEveryProblemWithRowAndColumn() {
        List<ImportErrorDTO> errors = new ArrayList<>();
        Person p = validator.validate(row("", "Silva", "invalido", "31/02/1990", "abc"), errors);

        assertNull(p);
        assertEquals(4, errors.size());   // nome, e-mail, data e salário
        assertEquals(2, errors.get(0).row());
    }
}
```

### 20.4 Teste do controller (`@WebMvcTest` + `MockMvc`)

```java
@WebMvcTest(PersonImportExportController.class)
class PersonImportExportControllerTest {

    @Autowired MockMvc mockMvc;

    @MockitoBean PersonImportService importService;
    @MockitoBean CsvPersonWriter csvWriter;
    @MockitoBean ExcelPersonWriter excelWriter;

    @Test
    void importReturns200WhenNoErrors() throws Exception {
        when(importService.importFile(any())).thenReturn(new ImportResultDTO(2, 2, List.of()));

        MockMultipartFile file = new MockMultipartFile(
                "file", "pessoas.csv", "text/csv", "conteudo".getBytes());

        mockMvc.perform(multipart("/person/v2/import").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(2));
    }

    @Test
    void importReturns422WhenRowsHaveErrors() throws Exception {
        var error = new ImportErrorDTO(3, "E-mail", "E-mail inválido.");
        when(importService.importFile(any())).thenReturn(new ImportResultDTO(2, 0, List.of(error)));

        MockMultipartFile file = new MockMultipartFile("file", "p.csv", "text/csv", "x".getBytes());

        mockMvc.perform(multipart("/person/v2/import").file(file))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].row").value(3));
    }

    @Test
    void exportXlsxSendsDownloadHeaders() throws Exception {
        mockMvc.perform(get("/person/v2/export/xlsx"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("attachment")));
    }
}
```

> 🧪 **Teste de ida e volta (*round-trip*) — o melhor teste de integração:** exporte os dados, reimporte
> o arquivo gerado em um banco limpo (Testcontainers) e compare. Se passar, exportação e importação são
> consistentes entre si.

---

## 21. Testando manualmente

### 21.1 Arquivo de exemplo (`pessoas.csv`)

```csv
Nome;Sobrenome;E-mail;Data de Nascimento;Salário
Ana;Silva;ana@exemplo.com;15/03/1990;5.000,50
Bruno;Souza;bruno@exemplo.com;02/11/1985;3.200,00
Carla;Lima;carla@exemplo.com;20/07/1995;4.100,75
```

> Salve como **UTF-8** (no Excel: *Salvar como → CSV UTF-8*; no VS Code: canto inferior direito → UTF-8).

### 21.2 `curl`

```bash
# Importar
curl -X POST http://localhost:8080/person/v2/import \
     -F "file=@pessoas.csv"

# Exportar
curl -o pessoas.csv  http://localhost:8080/person/v2/export/csv
curl -o pessoas.xlsx http://localhost:8080/person/v2/export/xlsx
```

### 21.3 Postman

1. Método **POST** → `http://localhost:8080/person/v2/import`
2. Aba **Body** → **form-data**
3. Chave `file`, e no canto direito do campo troque **Text → File**
4. Selecione o arquivo → **Send**
5. Para exportar: **GET** → `/export/xlsx` → botão **Send and Download**

---

## 22. Problemas comuns

| Sintoma | Causa provável | Solução |
|---|---|---|
| `Jo�o` / acentos quebrados | CSV salvo em Windows-1252 | O leitor já faz *fallback*; ao exportar, o BOM resolve no Excel |
| Tudo numa única coluna ao abrir o CSV no Excel | Separador `,` num Excel que espera `;` | Exportamos com `;` (padrão BR) |
| `Colunas obrigatórias ausentes` | Cabeçalho diferente do esperado | Compare com `PersonColumn`; espaços/acentos/maiúsculas já são tolerados |
| `NoClassDefFoundError` (log4j / xmlbeans) | Conflito de dependências | `mvn dependency:tree`; não declare libs transitivas do POI manualmente |
| `Your InputStream was neither an OLE2 stream, nor an OOXML stream` | Arquivo não é Excel de verdade (ou é CSV renomeado) | A validação de *magic bytes* barra isso com mensagem amigável |
| `Zip bomb detected` | Arquivo malicioso/anormal | Comportamento **desejado**; não desative a proteção |
| `OutOfMemoryError` na importação | `.xlsx` enorme com `XSSFWorkbook` | Reduzir `max-rows`, usar leitura em *streaming* (seção 19) |
| Data aparece como `45000` | Célula sem formato de data | Na exportação, aplique `dateStyle`; na importação, o leitor trata datas formatadas |
| Datas trocando dia/mês | Mistura `dd/MM` × `MM/dd` | Formatos explícitos e **estritos** (`ResolverStyle.STRICT`) |
| CPF/CEP perdendo zero à esquerda (`00123` → `123`) | A célula foi gravada como número | Grave como **texto** e, na leitura, formate com `String.format("%011d", ...)` se necessário |
| `MaxUploadSizeExceededException` | Passou do limite do Spring | Ajuste `spring.servlet.multipart.max-file-size` e o handler 413 |
| Export abre vazio no navegador | Faltou `Content-Disposition: attachment` | Já tratado no método `download(...)` |
| `LazyInitializationException` no export | Acesso a relacionamento `LAZY` fora da transação | `JOIN FETCH` ou projeção/DTO na consulta |
| Batch de insert não funciona | ID `IDENTITY` | Trocar para `SEQUENCE` + `allocationSize` |

---

## 23. Desafios para praticar

Do mais fácil ao mais difícil:

1. **Endpoint de modelo:** `GET /person/v2/import/template` devolvendo um CSV só com o cabeçalho e uma linha de exemplo.
2. **Importação parcial:** adicione o parâmetro `?mode=partial` que grava as linhas válidas e reporta as inválidas.
3. **Filtro na exportação:** `GET /export/xlsx?minSalary=3000` usando *Specification* ou `@Query`.
4. **Segunda aba no Excel:** crie a aba "Resumo" com total de pessoas e média salarial (use fórmulas `=COUNTA(...)` e `=AVERAGE(...)`).
5. **Sanitização na importação:** rejeite ou limpe textos que comecem com `=`, `+`, `-`, `@`.
6. **Importar uma entidade com relacionamento** (ex.: `Book` com `author_id`): valide que o autor existe, consultando os IDs de uma vez.
7. **Importação assíncrona:** `@Async` + tabela `import_job` (status, progresso) + `GET /import/{jobId}`.
8. **Suporte a `.xls`:** `WorkbookFactory` já abre; ajuste o `SpreadsheetFileValidator` para aceitar a assinatura `D0 CF 11 E0`.
9. **Teste *round-trip*** com Testcontainers (exporta → limpa → importa → compara).
10. **Internacionalização:** mensagens de erro vindas do `MessageSource`.

---

## 24. Glossário

| Termo | Significado |
|---|---|
| **BOM** (*Byte Order Mark*) | Bytes `EF BB BF` no início de um arquivo UTF-8 que ajudam o Excel a detectar o encoding |
| **Magic bytes** | Primeiros bytes de um arquivo que revelam seu tipo real |
| **OOXML** | Formato aberto do Office (`.xlsx`, `.docx`): ZIP de XMLs |
| **Streaming** | Processar os dados "aos poucos", sem carregar tudo na memória |
| **Zip bomb** | Arquivo compactado minúsculo que expande para um tamanho gigantesco (ataque DoS) |
| **CSV injection** | Texto começando com `=`, `+`, `-`, `@` interpretado como fórmula pelo Excel |
| **Tudo ou nada** | Estratégia transacional: se algo falha, nada é gravado |
| **Round-trip** | Exportar e reimportar para provar que ambos os lados são consistentes |
| **DTO** | *Data Transfer Object*: objeto para trafegar dados entre camadas |
| **Multipart** | Tipo de requisição HTTP usado para enviar arquivos |
| **SXSSF / XSSF / HSSF** | Classes do POI: `.xlsx` em streaming / `.xlsx` em memória / `.xls` |

---

### ✅ Resumo em 10 linhas

1. Adicione `poi-ooxml` e `opencsv` ao `pom.xml` (com versão).
2. Defina as colunas **uma vez** no enum `PersonColumn`.
3. **Valide o arquivo** antes de ler (tamanho, extensão, *magic bytes*).
4. **Leia como texto cru** (`RawRow`) com `CsvSpreadsheetReader` ou `ExcelSpreadsheetReader`.
5. **Converta e valide** cada linha, acumulando erros com **linha e coluna**.
6. Detecte **duplicados** no arquivo e no banco.
7. Use **tudo ou nada** com `@Transactional` e `saveAll` em lote.
8. Exporte CSV com **BOM + `;`** e Excel com **`SXSSFWorkbook`** e estilos reutilizados.
9. Entregue com `Content-Disposition: attachment` e `StreamingResponseBody`.
10. **Teste** leitores, validador e controller — e proteja contra CSV injection e zip bomb.
