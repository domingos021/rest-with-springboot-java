package com.dinisjovete.restwithspringbootjava.services.person.v2;

import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonDTOV2;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonInsertDTOV2;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonPatchDTOV2;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonUpdateDTOV2;
import com.dinisjovete.restwithspringbootjava.data_model.entities.enums.PersonRole;
import com.dinisjovete.restwithspringbootjava.data_model.entities.person.v1.Person;
import com.dinisjovete.restwithspringbootjava.exception.ResourceConflictException;
import com.dinisjovete.restwithspringbootjava.exception.project_exception.ResourceNotFoundException;
import com.dinisjovete.restwithspringbootjava.mappers.mapperstruct.person.v2.PersonMapper_MapStructV2;
import com.dinisjovete.restwithspringbootjava.repositories.PersonRepository;
import com.dinisjovete.restwithspringbootjava.repositories.book.BookRepository;
import com.dinisjovete.restwithspringbootjava.services.upload_download.FileStorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/*
 * ============================================================================
 * PersonServiceV2
 * ----------------------------------------------------------------------------
 * Regras de negócio do CADASTRO de pessoas.
 *
 * Person não carrega livros, pedidos nem produtos: esses dados são tratados
 * pelos serviços e DTOs de cada contexto (Book, Order, Product).
 *
 * Fluxo de camadas:
 *
 *   Controller  -> recebe a requisição HTTP e valida a entrada
 *       |
 *   Service     -> aplica regras de negócio e coordena as operações
 *       |--> Mapper     (DTO <-> Entity)
 *       |--> Repository (acesso ao banco de dados)
 *       |--> FileStorageService (armazenamento dos arquivos no disco)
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
    private final FileStorageService fileStorageService;

    /**
     * Tamanho máximo do avatar em bytes, lido de app.avatar.max-size
     * (application.properties; padrão 2MB, sobrescrevível por AVATAR_MAX_SIZE).
     */
    private final long maxAvatarSizeBytes;

    // Construtor único: o Spring injeta as dependências sem precisar de @Autowired
    public PersonServiceV2(
            PersonRepository repository,
            BookRepository bookRepository,
            PersonMapper_MapStructV2 mapper,
            PasswordEncoder passwordEncoder,
            FileStorageService fileStorageService,
            // O Spring converte textos como "2MB" ou "500KB" em DataSize automaticamente.
            @Value("${app.avatar.max-size}") DataSize maxAvatarSize
    ) {
        this.repository = repository;
        this.bookRepository = bookRepository;
        this.mapper = mapper;
        this.passwordEncoder = passwordEncoder;
        this.fileStorageService = fileStorageService;
        this.maxAvatarSizeBytes = maxAvatarSize.toBytes();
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

        Person entity = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MESSAGE));

        return mapper.mapEntityToDto(entity);
    }

    /*
     * FIND ALL COM PAGINAÇÃO
     * Busca uma página de pessoas no repositório usando as informações de
     * paginação recebidas em pageable (página, tamanho e ordenação).
     * Converte cada entidade Person em PersonDTOV2 e preserva os metadados
     * da página, como número da página, tamanho e total de registros.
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

        // 1ª: verifica no repositório se já existe um registro com o mesmo e-mail.
        if (repository.existsByEmail(personDto.getEmail())) {
            throw new ResourceConflictException("E-mail já cadastrado!");
        }

        // 2ª: verifica no repositório se já existe um registro com o mesmo CPF.
        if (repository.existsByCpf(personDto.getCpf())) {
            throw new ResourceConflictException("CPF já cadastrado!");
        }

        // 3ª: converte o DTO em entidade para aplicar as regras de negócio.
        Person person = mapper.mapDtoToEntity(personDto);

        // 4ª: a senha é obrigatória (@NotBlank no PersonInsertDTOV2) e nunca é salva em texto puro.
        /*
         * Verifica se a senha foi informada
         * (não é nula) e se contém pelo menos
         * um caractere (não está vazia).
         */
        if (personDto.getPassword() != null && !personDto.getPassword().isEmpty()) {
            /*
             * Como a senha foi validada na verificação anterior,
             * ela é criptografada com BCrypt antes de ser
             * armazenada no banco de dados.
             */
            person.setPassword(passwordEncoder.encode(personDto.getPassword()));
        }

        /*
         * Se nenhum role for informado, define CLIENT como padrão.
         *
         * Isso evita que um usuário mal-intencionado tente criar
         * um registro com privilégios elevados, como ADMIN.
         *
         * Além disso, a validação do role é realizada no DTO,
         * que aceita apenas os valores definidos no enum PersonRole.
         */
        if (person.getRole() == null) {
            person.setRole(PersonRole.CLIENT);
        }

        /*
         * Se todas as verificações acima forem atendidas,
         * salva o novo usuário no banco de dados.
         */
        Person savedPerson = repository.save(person);

        /*
         * Retorna o DTO de resposta, que não expõe a senha
         * nem outros dados internos.
         *
         * A conversão é realizada pelo MapStruct, que gera
         * o código de mapeamento em tempo de compilação.
         *
         * O mesmo DTO é utilizado nos métodos findById e
         * findAll, garantindo consistência nas respostas da API.
         */
        return mapper.mapEntityToDto(savedPerson);
    }

    /*
     * UPDATE
     * Busca a entidade existente, copia somente os campos permitidos do
     * PersonUpdateDTOV2 (id, cpf, email, senha e role permanecem intactos)
     * e devolve o DTO atualizado.
     *
     * Como a entidade é gerenciada dentro da transação, o Hibernate grava
     * a alteração no commit; o save() mantém a intenção explícita.
     */
    @Transactional
    public PersonDTOV2 update(Long id, PersonUpdateDTOV2 dto) {

        logger.info("Updating one Person!");

        Person entity = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MESSAGE));

        mapper.updateEntityFromDTO(dto, entity);

        Person updatedPerson = repository.save(entity);

        return mapper.mapEntityToDto(updatedPerson);
    }

    /*
     * DELETE
     * Uma pessoa que é autora de livros não pode ser removida: o livro exige
     * um autor (author_id NOT NULL) e as vidas das entidades são independentes,
     * sem exclusão em cascata. Nesse caso retorna HTTP 409.
     *
     * Quando a entidade Order existir, a mesma checagem vale para pedidos:
     * orderRepository.existsByPersonId(id).
     */
    @Transactional
    public void delete(Long id) {

        logger.info("Deleting one Person!");

        Person entity = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MESSAGE));

        if (bookRepository.existsByAuthorId(id)) {
            throw new ResourceConflictException(
                    "Pessoa possui livros cadastrados e não pode ser removida!");
        }

        String avatarToDelete = entity.getAvatar();

        repository.delete(entity);

        // O arquivo só é removido depois que a exclusão da pessoa for confirmada no banco.
        registerFileDeletionAfterCommit(avatarToDelete);
    }

    /*
     * PATCH
     * Busca a entidade existente pelo ID. Utiliza o MapStruct para atualizar
     * apenas os campos informados no PersonPatchDTOV2 (graças à estratégia de
     * ignorar nulos), preservando os demais dados e salvando no banco.
     */
    @Transactional
    public PersonDTOV2 patch(Long id, PersonPatchDTOV2 patchDTO) {

        logger.info("Patching one Person!");

        Person entity = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MESSAGE));

        // Atualiza in-place apenas os campos presentes no DTO (campos null são ignorados).
        mapper.updateEntityFromPatchDTO(patchDTO, entity);

        Person patchedPerson = repository.save(entity);

        return mapper.mapEntityToDto(patchedPerson);
    }

    /**
     * Armazena ou substitui o avatar de uma pessoa.
     *
     * <p>O arquivo novo é salvo antes de sua chave ser persistida. Se a transação
     * falhar, o arquivo novo é removido. Após o commit, o arquivo anterior é excluído.</p>
     *
     * @param id identificador da pessoa
     * @param file imagem enviada para ser usada como avatar
     * @return DTO da pessoa atualizado
     */
    @Transactional
     // Recebe do controller o ID da pessoa e o arquivo do novo avatar.
    public PersonDTOV2 uploadAvatar(Long id, MultipartFile file) {
        // Busca a pessoa no banco. Se o ID não existir, lança uma exceção.
        Person person = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MESSAGE));

        // Guarda a chave do avatar atual para removê-lo somente depois do commit.
        String previousAvatar = person.getAvatar();

        // Valida o formato e o tamanho e armazena o novo arquivo.
        // O método retorna a chave gerada, que será associada à pessoa no banco.
        String newAvatar = fileStorageService.storeFile(
                file,
                FileStorageService.IMAGE_EXTENSIONS,
                maxAvatarSizeBytes
        );

        // Atualiza a entidade gerenciada pelo Hibernate.
        // A chave é o nome do arquivo; o caminho completo é construído
        // pelo FileStorageService quando necessário.
        person.setAvatar(newAvatar);

        // Registra a limpeza dos arquivos conforme o resultado da transação:
        // em caso de rollback, remove o arquivo novo; após o commit,
        // remove o avatar anterior, se existir.
        registerAvatarFileSynchronization(newAvatar, previousAvatar);

        // Persiste as alterações no commit da transação.
        Person savedPerson = repository.save(person);

        // Converte a entidade atualizada para DTO e retorna ao controller.
        return mapper.mapEntityToDto(savedPerson);
    }

    /**
     * Carrega o avatar associado à pessoa.
     *
     * @param id identificador da pessoa
     * @return avatar como recurso do Spring
     * @throws ResourceNotFoundException se a pessoa não existir ou não tiver avatar
     */
    @Transactional(readOnly = true)
    public Resource getAvatar(Long id) {
        Person person = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MESSAGE));

        if (person.getAvatar() == null || person.getAvatar().isBlank()) {
            throw new ResourceNotFoundException(
                    "Esta pessoa não possui avatar cadastrado.");
        }

        return fileStorageService.loadFileAsResource(person.getAvatar());
    }

    /**
     * Remove o avatar de uma pessoa.
     *
     * <p>A chave é limpa no banco e o arquivo só é excluído do disco depois do commit.
     * Se a pessoa não tiver avatar, a operação não altera nada (idempotente).</p>
     *
     * @param id identificador da pessoa
     * @return DTO da pessoa atualizado
     * @throws ResourceNotFoundException se a pessoa não existir
     */
    @Transactional
    public PersonDTOV2 deleteAvatar(Long id) {
        logger.info("Deleting Person avatar!");

        Person person = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MESSAGE));

        String avatarToDelete = person.getAvatar();

        person.setAvatar(null);
        Person savedPerson = repository.save(person);

        registerFileDeletionAfterCommit(avatarToDelete);

        return mapper.mapEntityToDto(savedPerson);
    }

    /**
     * Remove o arquivo novo em caso de rollback e o arquivo anterior após o commit.
     *
     * @param newAvatar nome do novo arquivo armazenado
     * @param previousAvatar nome do arquivo anterior, se existir
     */
    private void registerAvatarFileSynchronization(
            String newAvatar,
            String previousAvatar
    ) {
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        if (previousAvatar != null
                                && !previousAvatar.isBlank()
                                && !previousAvatar.equals(newAvatar)) {
                            deleteFileQuietly(previousAvatar);
                        }
                    }

                    @Override
                    public void afterCompletion(int status) {
                        // Só apaga com rollback confirmado. Em STATUS_UNKNOWN (resultado incerto
                        // do commit) o arquivo é mantido: um arquivo órfão é menos grave que
                        // uma referência quebrada no banco.
                        if (status == TransactionSynchronization.STATUS_ROLLED_BACK) {
                            deleteFileQuietly(newAvatar);
                        }
                    }
                }
        );
    }

    /**
     * Agenda a exclusão de um arquivo para depois do commit da transação atual.
     *
     * <p>Se a transação sofrer rollback, o arquivo é mantido, pois o banco ainda
     * poderá referenciá-lo.</p>
     *
     * @param fileName nome do arquivo a excluir após o commit
     */
    private void registerFileDeletionAfterCommit(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        deleteFileQuietly(fileName);
                    }
                }
        );
    }

    /**
     * Tenta excluir um arquivo sem mascarar o resultado da operação principal.
     *
     * @param fileName nome do arquivo a excluir
     */
    private void deleteFileQuietly(String fileName) {
        try {
            fileStorageService.deleteFile(fileName);
        } catch (RuntimeException exception) {
            logger.warn(
                    "Não foi possível excluir o arquivo armazenado '{}'.",
                    fileName,
                    exception
            );
        }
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
 *   - Métodos que gravam (create, update, delete, patch, uploadAvatar, deleteAvatar) -> @Transactional
 *   - Métodos que só leem (findById, findAll, getAvatar)              -> @Transactional(readOnly = true)
 *
 * Fica no Service porque é onde as regras de negócio e as operações no banco
 * se juntam. Controller e Mapper não acessam o banco, e o Repository já é
 * transacional nas operações do JpaRepository.
 *
 * Observação: só métodos públicos chamados de FORA da classe são interceptados.
 * Chamar outro método da mesma classe (this.metodo()) ignora a anotação.
 * ============================================================================
 */