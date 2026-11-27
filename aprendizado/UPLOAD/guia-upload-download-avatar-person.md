# Guia de integração: camada genérica de arquivos e avatar em Person v2

Este guia descreve como usar a camada genérica de upload e download no fluxo de avatar de Person v2. A camada de arquivos não conhece Person nem qualquer outra entidade. Cada service de domínio associa a chave do arquivo ao registro correspondente.

A migration V10 adiciona a coluna nullable avatar à tabela person. Essa coluna guarda somente o nome/chave do arquivo, por exemplo, UUID + extensão. O arquivo fica no diretório definido por file.upload-dir.

## 1. Princípios da integração

- O banco guarda somente a chave do arquivo, nunca os bytes, um caminho físico ou uma URL completa.
- A camada de armazenamento é genérica e não contém regras de Person, Product, Book ou outra entidade.
- O service da entidade coordena banco de dados e armazenamento.
- O controller recebe e responde HTTP; não monta caminhos físicos nem grava arquivos diretamente.
- A resposta de Person v2 usa HATEOAS. O assembler cria o link do avatar quando existe uma chave cadastrada.
- O avatar é opcional. Uma pessoa pode ser criada sem avatar e enviar a imagem depois.
- O upload do avatar usa PUT /person/v2/{id}/avatar. Esse endpoint cria o primeiro avatar ou substitui o existente.
- O GET /person/v2/{id}/avatar entrega os bytes da imagem.

## 2. Fluxo por camada

### Upload ou substituição

Cliente envia multipart/form-data
→ PersonControllerV2 recebe MultipartFile
→ PersonServiceV2 busca Person
→ FileStorageService valida e grava o novo arquivo
→ PersonServiceV2 atualiza person.avatar com a chave gerada
→ repository salva a entidade
→ após o commit, o arquivo antigo é removido
→ MapStruct converte a entidade em PersonDTOV2
→ assembler adiciona os links HATEOAS

Se a transação do banco falhar, o arquivo novo é removido. Se a exclusão do arquivo antigo falhar após o commit, a falha é registrada em log; o avatar novo permanece válido.

### Download

Cliente chama GET /person/v2/{id}/avatar
→ PersonControllerV2 delega ao PersonServiceV2
→ PersonServiceV2 busca a pessoa e lê person.avatar
→ FileStorageService carrega o Resource pela chave
→ controller responde com os bytes, Content-Type e disposição inline

O nome usado no download vem do banco, localizado pelo ID da pessoa. O cliente não escolhe nome nem caminho.

## 3. Camada genérica de upload e download

### FileStorageService

Esta classe serve a qualquer fluxo que precise armazenar arquivos. Ela não deve importar ou mencionar classes de Person, Product ou Book.

Responsabilidades genéricas:

- validar extensão e conteúdo;
- armazenar um arquivo e devolver uma chave gerada pelo servidor;
- armazenar vários arquivos conforme a regra já existente de tudo ou nada;
- carregar um arquivo como Resource pela chave;
- excluir um arquivo pela chave;
- manter a proteção contra path traversal dentro do próprio serviço.

A versão preparada para os fluxos de imagem deve expor:

~~~java
public static final Set<String> IMAGE_EXTENSIONS =
        Set.of("jpg", "jpeg", "png");

public String storeFile(MultipartFile file);

public String storeFile(
        MultipartFile file,
        Set<String> allowedExtensions
);

public String storeFile(
        MultipartFile file,
        Set<String> allowedExtensions,
        long maxSizeBytes
);

public List<String> storeFiles(MultipartFile[] files);

public Resource loadFileAsResource(String fileName);

public void deleteFile(String fileName);
~~~

O método sem extensões mantém as regras do upload genérico. O método com extensões permite restringir formatos sem alterar a lista global. O método com maxSizeBytes permite que cada fluxo aplique seu próprio limite.

Para avatar, PersonServiceV2 chama o método com IMAGE_EXTENSIONS e o limite de 2 MB. Esse limite é uma regra do fluxo de Person, não da camada genérica.

A validação deve aceitar apenas extensões que o serviço realmente conhece e para as quais possui uma validação de conteúdo. Se um novo formato for adicionado, como webp, é necessário implementar também a validação de assinatura correspondente.

### FileController e UploadFileResponseDTO

O FileController e o UploadFileResponseDTO pertencem ao upload genérico. Eles continuam independentes de Person e não precisam mudar para o avatar.

O endpoint genérico /file/upload continua chamando storeFile(file). O endpoint de avatar é próprio de Person e chama o FileStorageService através do PersonServiceV2.

### FileStorageConfig e application.properties

A propriedade file.upload-dir permanece como está. Ela configura o diretório comum de armazenamento.

Os limites multipart globais também permanecem como estão para não reduzir o tamanho permitido ao upload genérico. A propriedade spring.servlet.multipart.file-size-threshold controla quando o multipart temporário passa a ser gravado em disco; ela não é um limite máximo de arquivo.

O limite específico de avatar é aplicado no PersonServiceV2 ao chamar storeFile com maxSizeBytes. Se app.avatar.max-size permanecer no application.properties, ele precisa ser ligado à configuração; na implementação com constante MAX_AVATAR_SIZE_BYTES, essa propriedade não é lida e deve ser removida para não aparentar estar ativa.

## 4. Persistência na entidade Person

A V10 já cria a coluna nullable avatar. A entidade principal compartilhada por v1 e v2 deve conter o campo:

~~~java
@Column(name = "avatar", nullable = true, length = 255)
private String avatar;
~~~

O valor é String e guarda somente o nome/chave do arquivo.

Adicione getter e setter. Se o construtor atual receber avatar como parâmetro, mantenha também a assinatura anterior como sobrecarga, delegando ao construtor novo com avatar null. Isso mantém compatibilidade com o seed e demais chamadas existentes. O avatar não deve ser adicionado a equals ou hashCode.

Não edite uma migration V10 que já tenha sido aplicada. Se o esquema precisar de outra mudança, crie uma nova migration.

## 5. DTOs e MapStruct

### DTOs de entrada

PersonInsertDTOV2, PersonUpdateDTOV2 e PersonPatchDTOV2 não recebem o arquivo. O upload é multipart em endpoint próprio. A criação atual da pessoa continua aceitando JSON, XML ou YAML e funciona sem avatar.

### DTO de resposta

PersonDTOV2 já estende RepresentationModel. Ele não precisa expor a chave nem uma propriedade de URL do avatar. Para permitir que o assembler saiba se a chave existe, o DTO mantém apenas um sinal interno ignorado pela serialização:

~~~java
@JsonIgnore
private boolean avatarAvailable;

@JsonIgnore
public boolean isAvatarAvailable() {
    return avatarAvailable;
}

@JsonIgnore
public void setAvatarAvailable(boolean avatarAvailable) {
    this.avatarAvailable = avatarAvailable;
}
~~~

Esse indicador não aparece como campo JSON, XML ou YAML.

### Mapper MapStruct

No método de entidade para DTO, configure o indicador com base no campo da entidade:

~~~java
@Mapping(
        target = "avatarAvailable",
        expression = "java(person.getAvatar() != null && !person.getAvatar().isBlank())"
)
PersonDTOV2 mapEntityToDto(Person person);
~~~

Assim, findById, findAll, create, update, patch e uploadAvatar produzem DTOs com o indicador correto.

## 6. Assembler HATEOAS

O assembler continua responsável pelos links HTTP da representação:

- adicionar a relação avatar somente quando person.isAvatarAvailable() for true;
- adicionar a relação upload-avatar para permitir criar o primeiro avatar ou substituir o existente.

O link avatar aponta para PersonControllerV2.getAvatar(id). O link upload-avatar aponta para PersonControllerV2.uploadAvatar(id, null). Não montar URL manualmente e não colocar Path no DTO ou no assembler.

## 7. PersonServiceV2

PersonServiceV2 coordena a operação porque conhece a entidade, o repository e o FileStorageService. Ele não recebe nem devolve Path.

### Dependências e limite

Injete FileStorageService pelo construtor e mantenha o limite específico do avatar:

~~~java
private static final long MAX_AVATAR_SIZE_BYTES = 2L * 1024 * 1024;
~~~

### Upload ou substituição

O método uploadAvatar(Long id, MultipartFile file) deve:

1. buscar Person ou lançar a exceção not-found existente;
2. guardar o nome atual de person.avatar;
3. salvar o novo arquivo com IMAGE_EXTENSIONS e MAX_AVATAR_SIZE_BYTES;
4. colocar a nova chave em person.avatar;
5. salvar Person no repository;
6. remover a chave nova em caso de rollback;
7. remover a chave antiga somente depois do commit;
8. converter a entidade salva para PersonDTOV2.

Como disco e banco não participam da mesma transação, use sincronização da transação: em rollback, remova o arquivo novo; após commit, tente remover o antigo. Falha de limpeza deve gerar log e não invalidar o avatar que já foi persistido.

### Leitura

O método getAvatar(Long id) deve buscar Person, lançar not-found quando a pessoa não existir ou não tiver avatar e chamar loadFileAsResource(person.getAvatar()). A exceção de arquivo ausente também deve ser convertida pelo handler global para 404.

### Exclusão da pessoa

Ao excluir uma pessoa que possui avatar, capture a chave e agende a remoção do arquivo para depois do commit da exclusão. Se houver rollback, o arquivo permanece disponível para a referência ainda existente no banco. Preserve as regras atuais, como impedir a exclusão de uma pessoa que seja autora de livros.

## 8. Controller e documentação

PersonControllerV2 continua sem regras de negócio. Ele declara as rotas e delega ao service.

### Upload ou substituição

- Método: PUT
- Caminho: /person/v2/{id}/avatar
- Content-Type da requisição: multipart/form-data
- Nome do campo multipart: file
- Resposta: PersonDTOV2 com links HATEOAS
- Erros principais: arquivo inválido ou acima de 2 MB → 400; pessoa inexistente → 404

O controller deve retornar assemblerV2.addLinks(service.uploadAvatar(id, file)).

### Download

- Método: GET
- Caminho: /person/v2/{id}/avatar
- Resposta: Resource com Content-Type correspondente ao arquivo e Content-Disposition inline
- Pessoa inexistente ou sem avatar → 404

O Content-Type pode ser resolvido pelo nome do Resource com MediaTypeFactory, usando application/octet-stream como fallback. Não use resource.getFile() para descobrir o MIME; o endpoint deve depender do Resource e do nome, não de obter um objeto File.

### PersonControllerDocsV2

A interface declara e documenta uploadAvatar(Long id, MultipartFile file) e getAvatar(Long id). As anotações de documentação OpenAPI ficam na interface. As anotações de roteamento e vínculo de parâmetros do Spring MVC ficam no controller.

Documente o campo multipart file, os formatos jpg/jpeg/png, o limite de tamanho, os retornos 200, 400 e 404, e que o GET responde 404 quando a pessoa não tem avatar.

## 9. Reaproveitamento em outras entidades

Para outra entidade, como Product ou Book, reutilize FileStorageService. O service dessa entidade é responsável por:

- ter sua própria coluna ou tabela com a chave do arquivo;
- validar o contexto e o limite aplicável;
- associar ou substituir o arquivo;
- construir sua representação ou link HTTP.

Uma entidade com uma única imagem pode seguir um fluxo semelhante ao avatar. Uma galeria de imagens de produto normalmente precisa de uma tabela filha com uma linha por imagem e campos de ordenação; não deve ser modelada automaticamente como uma única coluna em product.

A camada de armazenamento não deve ser duplicada por entidade nem receber regras de domínio.

## 10. Preparação para nuvem

A implementação atual usa disco local. Quando houver necessidade real de nuvem, extraia uma interface de armazenamento com operações como store, load e delete, e faça PersonServiceV2 depender dessa abstração em vez da implementação concreta.

A chave persistida continua sendo uma String. URL pública ou assinada deve ser gerada na resposta, nunca salva no banco. URLs assinadas podem expirar; a chave é a referência estável para leitura e exclusão.

Durante uma migração, copie os objetos preservando as chaves e valide que as referências do banco correspondem a objetos disponíveis antes de desativar o armazenamento antigo.

## 11. Verificações recomendadas

- Upload aceita jpg, jpeg e png com conteúdo correspondente e rejeita formatos inválidos.
- Upload acima do limite do avatar é rejeitado sem alterar a chave anterior.
- Criação de Person sem avatar continua funcionando.
- Substituição persiste a nova chave e só remove o arquivo anterior após commit.
- Rollback remove o arquivo novo e preserva o antigo.
- GET retorna a imagem correta e 404 para pessoa sem avatar.
- O assembler só inclui avatar quando avatarAvailable é true e disponibiliza upload-avatar.
- Exclusão de Person remove o arquivo associado depois do commit.
- Upload genérico continua aceitando os formatos e tamanhos permitidos pelas configurações atuais.
- Tentativa de path traversal continua rejeitada pelo FileStorageService.

## Ordem de implementação

1. Confirmar a migration V10 e o campo nullable na entidade Person.
2. Preservar compatibilidade do construtor usado pelo seed.
3. Confirmar no FileStorageService as sobrecargas de storeFile, IMAGE_EXTENSIONS e deleteFile.
4. Atualizar o DTO de saída com o indicador interno avatarAvailable.
5. Configurar o MapStruct para preencher avatarAvailable.
6. Atualizar o assembler para adicionar avatar condicionalmente e upload-avatar.
7. Integrar o armazenamento no PersonServiceV2, incluindo commit e rollback.
8. Implementar os endpoints e a documentação na v2.
9. Revisar o handler de exceções para erros de arquivo e de pessoa.
10. Verificar o fluxo completo e a continuidade do upload genérico.

