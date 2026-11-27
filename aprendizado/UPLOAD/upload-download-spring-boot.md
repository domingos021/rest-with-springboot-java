# Upload e download de arquivos com Spring Boot

Este material apresenta um fluxo simples para receber arquivos enviados pelo cliente e disponibilizá-los para download em uma API REST.

> Os exemplos usam armazenamento local para facilitar o aprendizado. Em produção, considere armazenar os arquivos em um serviço próprio, como S3 ou Azure Blob Storage, e manter no banco de dados apenas os metadados e a chave do arquivo.

## Visão geral

### Upload

```text
Cliente seleciona um arquivo
          |
          | POST /api/files
          | Content-Type: multipart/form-data
          v
FileController
          |
          | recebe MultipartFile
          v
FileStorageService
          |
          | valida e grava o conteúdo
          v
Diretório de armazenamento
          |
          | retorna o identificador
          v
Cliente recebe HTTP 201 Created
```

### Download

```text
Cliente solicita um arquivo
          |
          | GET /api/files/{id}
          v
FileController
          |
          | pede o arquivo pelo identificador
          v
FileStorageService
          |
          | localiza o arquivo
          v
API responde com os bytes e os cabeçalhos HTTP
          |
          v
Navegador ou cliente salva/abre o arquivo
```

## 1. Configuração

Defina o diretório de armazenamento no `application.properties`:

```properties
file.upload-dir=uploads
spring.servlet.multipart.max-file-size=10MB
spring.servlet.multipart.max-request-size=10MB
```

- `max-file-size` limita o tamanho de cada arquivo.
- `max-request-size` limita o tamanho total da requisição.
- O caminho `uploads` é relativo ao diretório de execução da aplicação. Em produção, prefira configurar um caminho persistente fora do pacote da aplicação.

## 2. Serviço de armazenamento

O serviço abaixo cria o diretório quando necessário, gera um identificador interno e não usa o nome enviado pelo cliente como caminho de gravação.

```java
package com.dinisjovete.restwithspringbootjava.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Service
public class FileStorageService {

    private final Path storageLocation;

    public FileStorageService(@Value("${file.upload-dir}") String uploadDir) {
        this.storageLocation = Paths.get(uploadDir)
                .toAbsolutePath()
                .normalize();
    }

    public StoredFile store(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("O arquivo não pode estar vazio.");
        }

        String originalFilename = StringUtils.cleanPath(
                file.getOriginalFilename() == null
                        ? "arquivo"
                        : file.getOriginalFilename());

        if (originalFilename.isBlank() || originalFilename.contains("..")) {
            throw new IllegalArgumentException("Nome de arquivo inválido.");
        }

        Files.createDirectories(storageLocation);

        String id = UUID.randomUUID().toString();
        Path target = storageLocation.resolve(id).normalize();

        if (!target.getParent().equals(storageLocation)) {
            throw new IllegalArgumentException("Caminho de arquivo inválido.");
        }

        try (InputStream inputStream = file.getInputStream()) {
            Files.copy(inputStream, target, StandardCopyOption.REPLACE_EXISTING);
        }

        return new StoredFile(
                id,
                originalFilename,
                file.getContentType(),
                file.getSize());
    }

    public Path load(String id) {
        if (id == null || !id.matches("[0-9a-fA-F-]{36}")) {
            throw new IllegalArgumentException("Identificador de arquivo inválido.");
        }

        Path file = storageLocation.resolve(id).normalize();
        if (!file.getParent().equals(storageLocation) || !Files.isRegularFile(file)) {
            throw new FileNotFoundException(id);
        }

        return file;
    }

    public record StoredFile(
            String id,
            String originalFilename,
            String contentType,
            long size) {
    }

    public static class FileNotFoundException extends RuntimeException {
        public FileNotFoundException(String id) {
            super("Arquivo não encontrado: " + id);
        }
    }
}
```

O identificador aleatório é usado como nome físico do arquivo. O nome original pode ser armazenado como metadado para aparecer ao cliente no download.

> Para um projeto real, persista `id`, nome original, tipo de conteúdo, tamanho e localização em um banco de dados. Assim a aplicação consegue recuperar o nome original e outros metadados após reiniciar.

## 3. Endpoint de upload

`MultipartFile` representa o arquivo enviado em uma requisição `multipart/form-data`.

```java
package com.dinisjovete.restwithspringbootjava.controller;

import com.dinisjovete.restwithspringbootjava.service.FileStorageService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/files")
public class FileController {

    private final FileStorageService fileStorageService;

    public FileController(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadResponse> upload(
            @RequestPart("file") MultipartFile file) throws IOException {

        FileStorageService.StoredFile stored = fileStorageService.store(file);

        UploadResponse response = new UploadResponse(
                stored.id(),
                stored.originalFilename(),
                stored.contentType(),
                stored.size());

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    public record UploadResponse(
            String id,
            String filename,
            String contentType,
            long size) {
    }
}
```

### Enviando o arquivo

Com `curl`:

```bash
curl -X POST http://localhost:8080/api/files \
  -F "file=@./documento.pdf"
```

O cliente envia o arquivo no campo chamado `file`. O campo precisa corresponder ao nome usado em `@RequestPart("file")`.

Exemplo de resposta:

```json
{
  "id": "f87f15c0-ea83-4d69-b021-40b33bdc5b09",
  "filename": "documento.pdf",
  "contentType": "application/pdf",
  "size": 48231
}
```

`201 Created` indica que o arquivo foi recebido e armazenado.

## 4. Endpoint de download

Para o download, a API lê o arquivo e devolve seus bytes. O cabeçalho `Content-Disposition` sugere ao navegador o nome do arquivo.

Adicione este método ao `FileController`:

```java
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.net.MalformedURLException;
import java.nio.file.Path;

@GetMapping("/{id}")
public ResponseEntity<Resource> download(@PathVariable String id)
        throws MalformedURLException {

    Path file = fileStorageService.load(id);
    Resource resource = new UrlResource(file.toUri());

    String filename = id; // Substitua pelo nome original recuperado dos metadados.

    return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .header(HttpHeaders.CONTENT_DISPOSITION,
                    "attachment; filename=\"" + filename + "\"")
            .body(resource);
}
```

O método `load` retorna uma exceção quando o identificador é inválido ou o arquivo não existe. No exemplo acima, o nome original não é persistido; por isso, o identificador é usado como nome no download. Para retornar o nome original, busque-o junto dos metadados do arquivo.

Faça a requisição:

```bash
curl -OJ http://localhost:8080/api/files/f87f15c0-ea83-4d69-b021-40b33bdc5b09
```

- `Content-Type: application/octet-stream` informa que o corpo contém bytes de um arquivo.
- `Content-Disposition: attachment` orienta o navegador a baixar o conteúdo.
- O identificador deve ser o valor retornado pelo upload.

## 5. Tratamento de erros

Uma API pode padronizar os erros de arquivo no seu `@RestControllerAdvice`:

| Situação | Status HTTP sugerido |
|---|---:|
| Arquivo vazio ou inválido | `400 Bad Request` |
| Arquivo acima do limite configurado | `413 Payload Too Large` |
| Arquivo não encontrado | `404 Not Found` |
| Falha inesperada ao ler ou gravar | `500 Internal Server Error` |

Exemplo de tratamento para o erro de arquivo inexistente, adaptável ao handler global do projeto:

```java
@ExceptionHandler(FileStorageService.FileNotFoundException.class)
public ResponseEntity<ExceptionResponse> handleFileNotFound(
        FileStorageService.FileNotFoundException exception,
        WebRequest request) {

    ExceptionResponse response = new ExceptionResponse(
            new Date(),
            exception.getMessage(),
            request.getDescription(false));

    return new ResponseEntity<>(response, HttpStatus.NOT_FOUND);
}
```

O limite de tamanho configurado no Spring pode gerar uma exceção antes de o método do controller ser executado. Se precisar manter o mesmo formato JSON para esse caso, trate também a exceção de tamanho excedido no handler global, de acordo com a versão do Spring Boot usada pelo projeto.

## 6. Cuidados importantes

- Defina limites de tamanho no servidor e valide o conteúdo recebido.
- Não confie apenas no nome ou no `Content-Type` enviado pelo cliente; ambos podem ser falsificados.
- Gere um nome interno para o arquivo e não use diretamente a entrada do cliente como caminho.
- Restrinja os tipos de arquivo aceitos quando a aplicação tiver requisitos específicos.
- Proteja os endpoints com autenticação e autorização quando os arquivos não forem públicos.
- Evite retornar mensagens internas ou caminhos físicos do servidor nas respostas de erro.
- Para arquivos grandes, prefira streaming e armazenamento externo em vez de carregar todo o conteúdo na memória.
- Defina uma política de retenção e remoção dos arquivos.

## Resumo

```text
Upload:   POST /api/files  + multipart/form-data  ->  201 Created + identificador
Download: GET  /api/files/{id}                   ->  bytes do arquivo
```

O upload recebe `MultipartFile`; o serviço valida e armazena o conteúdo. O download localiza o arquivo pelo identificador e devolve um `Resource` com os cabeçalhos apropriados.
