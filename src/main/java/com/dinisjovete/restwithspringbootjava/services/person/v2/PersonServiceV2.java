package com.dinisjovete.restwithspringbootjava.services.person.v2;

import com.dinisjovete.restwithspringbootjava.csv_excel.file_importer.contract.FileImporter;
import com.dinisjovete.restwithspringbootjava.csv_excel.file_importer.factory.FileImporterFactory;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonDTOV2;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonInsertDTOV2;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonPatchDTOV2;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonUpdateDTOV2;
import com.dinisjovete.restwithspringbootjava.data_model.entities.enums.PersonRole;
import com.dinisjovete.restwithspringbootjava.data_model.entities.person.v1.Person;
import com.dinisjovete.restwithspringbootjava.exception.ResourceConflictException;
import com.dinisjovete.restwithspringbootjava.exception.excel_csv.InvalidFileContentException;
import com.dinisjovete.restwithspringbootjava.exception.excel_csv.UnsupportedFileFormatException;
import com.dinisjovete.restwithspringbootjava.exception.project_exception.ResourceNotFoundException;
import com.dinisjovete.restwithspringbootjava.mappers.mapperstruct.person.v2.PersonMapper_MapStructV2;
import com.dinisjovete.restwithspringbootjava.repositories.PersonRepository;
import com.dinisjovete.restwithspringbootjava.repositories.book.BookRepository;
import com.dinisjovete.restwithspringbootjava.services.upload_download.TransactionalFileCleanup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/*
 * ============================================================================
 * PersonServiceV2
 * ----------------------------------------------------------------------------
 * Regras de negócio do CADASTRO de pessoas.
 *
 * Person não carrega livros, pedidos nem produtos: esses dados são tratados
 * pelos serviços e DTOs de cada contexto (Book, Order, Product).
 * O avatar é tratado pelo PersonAvatarServiceV2.
 *
 * Fluxo de camadas:
 *
 *   Controller  -> recebe a requisição HTTP e valida a entrada
 *       |
 *   Service     -> aplica regras de negócio e coordena as operações
 *       |--> Mapper     (DTO <-> Entity)
 *       |--> Repository (acesso ao banco de dados)
 * ============================================================================
 */
@Service
public class PersonServiceV2 {

    private static final Logger logger =
            LoggerFactory.getLogger(PersonServiceV2.class);

    private static final String NOT_FOUND_MESSAGE =
            "Nenhum registro encontrado para este ID!";

    private final PersonRepository repository;
    private final BookRepository bookRepository; // usado para proteger a exclusão de autores
    private final PersonMapper_MapStructV2 mapper; // MapStruct: conversão gerada em tempo de compilação
    private final PasswordEncoder passwordEncoder;
    private final TransactionalFileCleanup fileCleanup; // remove o avatar depois do commit
    private final FileImporterFactory fileImporterFactory; // escolhe CSV ou XLSX pela extensão

    // Construtor único: o Spring injeta as dependências sem precisar de @Autowired
    public PersonServiceV2(
            PersonRepository repository,
            BookRepository bookRepository,
            PersonMapper_MapStructV2 mapper,
            PasswordEncoder passwordEncoder,
            TransactionalFileCleanup fileCleanup,
            FileImporterFactory fileImporterFactory
    ) {
        this.repository = repository;
        this.bookRepository = bookRepository;
        this.mapper = mapper;
        this.passwordEncoder = passwordEncoder;
        this.fileCleanup = fileCleanup;
        this.fileImporterFactory = fileImporterFactory;
    }

    /*
     * FIND BY ID
     * Busca a pessoa pelo ID. Se não existir, lança ResourceNotFoundException
     * (tratada pelo ControllerAdvice como HTTP 404).
     * A entidade é convertida em DTO para não expor dados internos, como a senha.
     */
    @Transactional(readOnly = true)
    public PersonDTOV2 findById(Long id) {

        logger.info("Finding one Person!");

        return mapper.mapEntityToDto(findPersonOrThrow(id));
    }

    /*
     * FIND ALL COM PAGINAÇÃO
     * Busca uma página de pessoas usando as informações de paginação recebidas
     * em pageable (página, tamanho e ordenação). Cada Person é convertida em
     * PersonDTOV2 e os metadados da página (número, tamanho e total de
     * registros) são preservados.
     */
    @Transactional(readOnly = true)
    public Page<PersonDTOV2> findAll(Pageable pageable) {

        logger.info("Finding all Persons with pagination!");

        return repository.findAll(pageable)
                .map(mapper::mapEntityToDto);
    }

    /*
     * CREATE
     * PersonInsertDTOV2 -> Person -> (regras) -> save -> PersonDTOV2
     *
     * Regras aplicadas:
     * - E-mail e CPF não podem estar cadastrados (HTTP 409).
     * - A senha é criptografada com BCrypt antes de salvar.
     * - Role padrão CLIENT quando nenhuma for informada.
     *
     * As constraints unique do banco continuam como última barreira para
     * requisições simultâneas.
     */
    @Transactional
    public PersonDTOV2 create(PersonInsertDTOV2 personDto) {

        logger.info("Creating a new Person!");

        if (repository.existsByEmail(personDto.getEmail())) {
            throw new ResourceConflictException("E-mail já cadastrado!");
        }

        if (repository.existsByCpf(personDto.getCpf())) {
            throw new ResourceConflictException("CPF já cadastrado!");
        }

        Person person = mapper.mapDtoToEntity(personDto);

        // A senha é obrigatória (@NotBlank em PersonInsertDTOV2) e nunca é salva
        // em texto puro: sobrescreve a cópia feita pelo mapper com o hash BCrypt.
        person.setPassword(passwordEncoder.encode(personDto.getPassword()));

        // O DTO só garante que o role pertença ao enum PersonRole. Quem pode
        // atribuir um role elevado (ex.: ADMIN) é decisão da camada de segurança.
        if (person.getRole() == null) {
            person.setRole(PersonRole.CLIENT);
        }

        Person savedPerson = repository.save(person);

        // O DTO de resposta não expõe a senha e é o mesmo usado em findById e
        // findAll, o que mantém as respostas da API consistentes.
        return mapper.mapEntityToDto(savedPerson);
    }

    /*
     * UPDATE
     * Copia somente os campos permitidos do PersonUpdateDTOV2 (id, cpf, email,
     * senha e role permanecem intactos) e devolve o DTO atualizado.
     *
     * Como a entidade é gerenciada dentro da transação, o Hibernate grava
     * a alteração no commit; o save() mantém a intenção explícita.
     */
    @Transactional
    public PersonDTOV2 update(Long id, PersonUpdateDTOV2 dto) {

        logger.info("Updating one Person!");

        Person entity = findPersonOrThrow(id);

        mapper.updateEntityFromDTO(dto, entity);

        Person updatedPerson = repository.save(entity);

        return mapper.mapEntityToDto(updatedPerson);
    }

    /*
     * PATCH
     * Atualiza apenas os campos informados no PersonPatchDTOV2: o MapStruct
     * ignora campos nulos, preservando os demais dados da entidade.
     */
    @Transactional
    public PersonDTOV2 patch(Long id, PersonPatchDTOV2 patchDTO) {

        logger.info("Patching one Person!");

        Person entity = findPersonOrThrow(id);

        mapper.updateEntityFromPatchDTO(patchDTO, entity);

        Person patchedPerson = repository.save(entity);

        return mapper.mapEntityToDto(patchedPerson);
    }

    /*
     * DELETE
     * Uma pessoa que é autora de livros não pode ser removida: o livro exige
     * um autor (author_id NOT NULL) e as vidas das entidades são independentes,
     * sem exclusão em cascata. Nesse caso retorna HTTP 409.
     *
     * Quando a entidade Order existir, a mesma checagem vale para pedidos:
     * orderRepository.existsByPersonId(id).
     *
     * O arquivo do avatar só é removido depois que a exclusão for confirmada
     * no banco.
     */
    @Transactional
    public void delete(Long id) {

        logger.info("Deleting one Person!");

        Person entity = findPersonOrThrow(id);

        if (bookRepository.existsByAuthorId(id)) {
            throw new ResourceConflictException(
                    "Pessoa possui livros cadastrados e não pode ser removida!");
        }

        String avatarToDelete = entity.getAvatar();

        repository.delete(entity);

        fileCleanup.deleteAfterCommit(avatarToDelete);
    }

    /*
     * MASS CREATION (IMPORTAÇÃO EM MASSA)
     * Importa pessoas de um arquivo CSV ou XLSX e devolve as pessoas criadas.
     *
     * Fluxo:
     * - valida o arquivo (vazio ou sem nome);
     * - a FileImporterFactory escolhe o importer pela extensão do arquivo;
     * - o importer converte as linhas em PersonDTOV2 (conteúdo inválido lança
     *   InvalidFileContentException, tratada como HTTP 400);
     * - cada DTO vira Person e todas são salvas de uma vez.
     *
     * Regras aplicadas:
     * - E-mail e CPF já cadastrados interrompem a importação (HTTP 409),
     *   como no create().
     * - O ID do arquivo é ignorado: a importação só CRIA pessoas. Sem isso,
     *   o saveAll trataria a entidade como existente e poderia atualizar
     *   uma pessoa já cadastrada sem avisar.
     * - A operação é "tudo ou nada": se uma pessoa falhar, nenhuma é salva.
     *
     * Erro de leitura do arquivo (IOException) é falha do servidor, então vira
     * UncheckedIOException (HTTP 500), e não erro do arquivo do usuário.
     */
    @Transactional
    public List<PersonDTOV2> massCreation(MultipartFile file) {

        logger.info("Importing people from file!");

        if (file == null || file.isEmpty()) {
            throw new InvalidFileContentException("Arquivo vazio!");
        }

        String fileName = file.getOriginalFilename();
        if (fileName == null) {
            throw new UnsupportedFileFormatException("Nome do arquivo inválido!");
        }

        try (InputStream is = file.getInputStream()) {

            FileImporter importer = fileImporterFactory.getFileImporter(fileName);

            List<PersonDTOV2> dtos = importer.importFile(is);

            List<Person> entities = new ArrayList<>();

            for (PersonDTOV2 dto : dtos) {

                if (repository.existsByEmail(dto.getEmail())) {
                    throw new ResourceConflictException("E-mail já cadastrado: " + dto.getEmail());
                }

                if (repository.existsByCpf(dto.getCpf())) {
                    throw new ResourceConflictException("CPF já cadastrado: " + dto.getCpf());
                }

                Person person = mapper.mapDtoToEntity(dto);
                person.setId(null); // só cria; nunca atualiza uma pessoa existente

                entities.add(person);
            }

            return repository.saveAll(entities).stream()
                    .map(mapper::mapEntityToDto)
                    .toList();

        } catch (IOException e) {
            throw new UncheckedIOException("Erro ao ler o arquivo!", e);
        }
    }

    // Busca a pessoa ou lança ResourceNotFoundException (HTTP 404).
    private Person findPersonOrThrow(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MESSAGE));
    }
}

/*
 * ============================================================================
 * POR QUE USAMOS @Transactional
 * ----------------------------------------------------------------------------
 * Uma transação agrupa várias operações no banco em um bloco único, do tipo
 * "tudo ou nada":
 *
 *   - Se o método termina sem erro  -> COMMIT   (todas as alterações são gravadas)
 *   - Se lança uma RuntimeException -> ROLLBACK (todas as alterações são desfeitas)
 *
 * Isso evita dados pela metade. Exemplo: criar um pedido e baixar o estoque;
 * se a baixa falhar, o pedido também é desfeito.
 *
 * Também mantém a entidade "gerenciada" pelo Hibernate durante o método:
 * alterações feitas nela são detectadas e gravadas automaticamente no commit
 * (dirty checking), e as checagens feitas antes de gravar (como e-mail
 * duplicado ou autor com livros) rodam no mesmo contexto da gravação.
 *
 * Onde é aplicada:
 *   - Métodos que gravam (create, update, patch, delete, massCreation) -> @Transactional
 *   - Métodos que só leem (findById, findAll)                          -> @Transactional(readOnly = true)
 *
 * Fica no Service porque é onde as regras de negócio e as operações no banco
 * se juntam. Controller e Mapper não acessam o banco, e o Repository já é
 * transacional nas operações do JpaRepository.
 *
 * Observação: só métodos públicos chamados de FORA da classe são interceptados.
 * Chamar outro método da mesma classe (this.metodo()) ignora a anotação.
 * ============================================================================
 */