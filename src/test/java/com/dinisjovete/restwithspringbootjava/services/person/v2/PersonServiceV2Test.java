package com.dinisjovete.restwithspringbootjava.services.person.v2;

import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonDTOV2;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonInsertDTOV2;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonUpdateDTOV2;
import com.dinisjovete.restwithspringbootjava.data_model.entities.enums.PersonRole;
import com.dinisjovete.restwithspringbootjava.data_model.entities.person.v1.Person;
import com.dinisjovete.restwithspringbootjava.exception.ResourceConflictException;
import com.dinisjovete.restwithspringbootjava.exception.project_exception.ResourceNotFoundException;
import com.dinisjovete.restwithspringbootjava.exception.upload.FileStorageException;
import com.dinisjovete.restwithspringbootjava.exception.upload.InvalidFileException;
import com.dinisjovete.restwithspringbootjava.mappers.mapperstruct.person.v2.PersonMapper_MapStructV2;
import com.dinisjovete.restwithspringbootjava.mocks.v2.MockPersonV2;
import com.dinisjovete.restwithspringbootjava.repositories.PersonRepository;
import com.dinisjovete.restwithspringbootjava.repositories.book.BookRepository;
import com.dinisjovete.restwithspringbootjava.services.upload_download.FileStorageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.unit.DataSize;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/*
 * ============================================================================
 * TESTE UNITÁRIO DA CAMADA DE SERVIÇO - PersonServiceV2
 * ============================================================================
 *
 * O QUE ESTÁ SENDO TESTADO
 * ------------------------
 * Apenas a classe PersonServiceV2, isolada de tudo que está ao redor dela:
 *
 *      Controller            <- fora do teste (não participa)
 *          |
 *      PersonServiceV2       <- UNIDADE TESTADA (código real, executado de verdade)
 *          |
 *     +----+-----------+----------------+
 *     |                |                |
 *  Repository        Mapper       PasswordEncoder
 *    (Mock)          (Mock)           (Mock)
 *
 * Nada de banco, nada de Spring, nada de BCrypt real. O Mockito cria "dublês"
 * das dependências e nós controlamos o que eles devolvem. Por isso o teste é
 * rápido (milissegundos) e, se falhar, o culpado só pode estar no Service.
 *
 *
 * V1 x V2 NESTE PROJETO
 * ---------------------
 * A V2 usa os DTOs próprios (PersonDTOV2, PersonInsertDTOV2, PersonUpdateDTOV2)
 * e o mapper PersonMapper_MapStructV2, mas continua trabalhando com a MESMA
 * entidade Person e o MESMO PersonRepository da V1. Por isso a entidade é
 * importada do pacote v1 e as regras de negócio testadas aqui são as mesmas.
 *
 *
 * O QUE UM TESTE DE SERVICE DEVE PROVAR
 * -------------------------------------
 * Boa parte dos métodos só delega (repository -> mapper). O valor do teste está
 * em proteger o que o Service REALMENTE decide:
 *
 *   - create():  criptografar a senha, aplicar a Role padrão CLIENT.
 *   - findById / update / delete: lançar ResourceNotFoundException quando o ID
 *     não existe e NÃO executar nenhuma escrita nesse caso.
 *   - uploadAvatar / deleteAvatar / delete: o arquivo do avatar só é apagado DEPOIS
 *     do commit (e o arquivo novo é apagado se houver rollback). O FileStorageService
 *     é um mock; a transação é simulada com TransactionSynchronizationManager.
 *
 * Por isso cada método tem o caminho feliz E o caminho de erro/borda.
 *
 *
 * PADRÃO DE ESCRITA: ARRANGE / ACT / ASSERT (+ VERIFY)
 * ----------------------------------------------------
 *   ARRANGE : monta os dados e ensina os mocks o que responder.
 *   ACT     : chama o método real do Service (uma única chamada).
 *   ASSERT  : confere o RESULTADO retornado.
 *   VERIFY  : confere as INTERAÇÕES (quem foi chamado, em que ordem, quem NÃO foi).
 *
 *
 * NOMES DOS TESTES
 * ----------------
 * Formato: metodo_quandoCondicao_resultadoEsperado
 * Quando um teste falha, o nome já diz qual regra quebrou, sem abrir o código.
 * ============================================================================
 */
@ExtendWith(MockitoExtension.class)
        /*
         * @ExtendWith(MockitoExtension.class)
         *
         * Liga o Mockito ao JUnit 5. Ele cria os @Mock, injeta no @InjectMocks e
         * descarta tudo ao final de cada teste.
         *
         * Detalhe importante: essa extensão usa STRICT STUBS. Se você ensinar um mock
         * com when(...) e o Service nunca chamar aquilo, o teste FALHA com
         * UnnecessaryStubbingException. Isso é bom: impede stubs "sobrando" que
         * enganam quem lê o teste.
         *
         * Observação sobre o ciclo de vida: NÃO usamos @TestInstance(PER_CLASS).
         * O padrão do JUnit é criar uma instância nova da classe para cada @Test, o que
         * isola completamente os testes (nenhum campo "vaza" de um para outro). PER_CLASS
         * só vale a pena quando precisamos de @BeforeAll não-estático, o que não é o caso.
         */
class PersonServiceV2Test {

    /*
     * Fábrica de dados fictícios (Test Data Builder). NÃO é um mock do Mockito:
     * é uma classe nossa que devolve objetos reais, preenchidos com valores
     * previsíveis. mockEntity(1) gera uma Person de id 1, mockDTO(1) um PersonDTOV2
     * de id 1, e assim por diante. O número é o "índice" usado nos valores.
     */
    private MockPersonV2 input;

    /*
     * Limite de avatar usado nos testes: 2 MB, o mesmo valor padrão de app.avatar.max-size.
     * O service recebe esse limite como DataSize no construtor e o converte em bytes.
     */
    private static final long MAX_AVATAR_BYTES = 2L * 1024 * 1024;

    /*
     * O PersonServiceV2 REAL, criado à mão no setUp().
     *
     * Por que não usamos mais @InjectMocks? O construtor do service recebe um DataSize
     * (o limite do avatar), que não é um mock. O @InjectMocks passaria null nesse
     * parâmetro e o construtor quebraria com NullPointerException. Criando com "new",
     * cada dependência fica explícita e o limite é um valor que controlamos.
     */
    private PersonServiceV2 service;

    /* @Mock: dublês das dependências. Não executam código real; devolvem o que mandarmos. */
    @Mock
    private PersonRepository repository;

    @Mock
    private PersonMapper_MapStructV2 mapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private BookRepository bookRepository;

    @Mock
    private FileStorageService fileStorageService;

    /*
     * Roda antes de CADA @Test. Como os mocks são recriados pelo Mockito a cada
     * teste, recriamos a fábrica de dados e o service.
     *
     * initSynchronization(): o service registra ações para "depois do commit" e
     * "depois do rollback" (apagar arquivos). Isso só funciona dentro de uma transação.
     * Num teste unitário não há transação do Spring, então ligamos a sincronização
     * manualmente. Sem isso, uploadAvatar, deleteAvatar e delete de uma pessoa com
     * avatar lançam IllegalStateException.
     */
    @BeforeEach
    void setUp() {
        input = new MockPersonV2();

        service = new PersonServiceV2(
                repository,
                bookRepository,
                mapper,
                passwordEncoder,
                fileStorageService,
                DataSize.ofMegabytes(2)
        );

        TransactionSynchronizationManager.initSynchronization();
    }

    /*
     * Desliga a sincronização ao final de cada teste. A sincronização fica presa à
     * thread; se não for limpa, "vaza" para o teste seguinte (e o initSynchronization
     * dele falharia com "Cannot activate transaction synchronization - already active").
     */
    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    // ========================================================================
    // Auxiliares para simular o fim da transação
    // ========================================================================

    /*
     * Simula um COMMIT: chama, nesta ordem, o que o Spring chamaria nas ações
     * registradas pelo service (afterCommit e depois afterCompletion COMMITTED).
     */
    private void simulateCommit() {
        List<TransactionSynchronization> synchronizations =
                TransactionSynchronizationManager.getSynchronizations();

        synchronizations.forEach(TransactionSynchronization::afterCommit);
        synchronizations.forEach(
                s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
    }

    /*
     * Simula o fim da transação sem commit (ROLLED_BACK ou UNKNOWN): o Spring só
     * chama afterCompletion, nunca afterCommit.
     */
    private void simulateCompletion(int status) {
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(status));
    }

    /* Imagem fictícia: o FileStorageService é mock, então o conteúdo não é validado. */
    private MockMultipartFile pngFile() {
        return new MockMultipartFile("file", "foto.png", "image/png", new byte[]{1, 2, 3});
    }

    // ========================================================================
    // findById
    // ========================================================================

    @Test
    @DisplayName("findById: quando a pessoa existe, devolve o DTO produzido pelo mapper")
    void findById_whenPersonExists_returnsMappedDto() {

        // ARRANGE
        // O repository (mock) "encontra" a entidade; o mapper (mock) a converte em DTO.
        Person entity = input.mockEntity(1);
        PersonDTOV2 dto = input.mockDTO(1);

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(mapper.mapEntityToDto(entity)).thenReturn(dto);

        // ACT
        PersonDTOV2 result = service.findById(1L);

        // ASSERT
        // assertSame compara a REFERÊNCIA: prova que o Service devolveu exatamente
        // o objeto que o mapper produziu, sem trocar nem montar outro por conta própria.
        assertSame(dto, result);

        // VERIFY
        verify(repository).findById(1L);
        verify(mapper).mapEntityToDto(entity);
        verifyNoMoreInteractions(repository, mapper); // nenhuma chamada extra e inesperada
    }

    @Test
    @DisplayName("findById: quando o ID não existe, lança ResourceNotFoundException")
    void findById_whenPersonDoesNotExist_throwsResourceNotFoundException() {

        // ARRANGE
        // Optional.empty() é o que o JPA devolve quando não há registro com o ID.
        when(repository.findById(1L)).thenReturn(Optional.empty());

        // ACT + ASSERT
        // assertThrows executa o lambda e passa se (e somente se) a exceção
        // esperada for lançada. Aqui a ação e a verificação acontecem juntas.
        assertThrows(ResourceNotFoundException.class, () -> service.findById(1L));

        // VERIFY
        // Sem entidade, não há o que converter: o mapper não pode ter sido acionado.
        verifyNoInteractions(mapper);
    }

    // ========================================================================
// findAll
// ========================================================================

    @Test
    @DisplayName("findAll: converte cada entidade em DTO e preserva a ordem")
    void findAll_whenThereArePeople_returnsAllMappedDtosInOrder() {

        // ARRANGE
        Person person1 = input.mockEntity(1);
        Person person2 = input.mockEntity(2);
        PersonDTOV2 dto1 = input.mockDTO(1);
        PersonDTOV2 dto2 = input.mockDTO(2);

        List<Person> personList = List.of(person1, person2);
        List<PersonDTOV2> dtoList = List.of(dto1, dto2);

        Pageable pageable = PageRequest.of(0, 2);
        Page<Person> personPage = new PageImpl<>(personList, pageable, personList.size());

        when(repository.findAll(pageable)).thenReturn(personPage);
        when(mapper.mapEntityToDto(person1)).thenReturn(dto1);
        when(mapper.mapEntityToDto(person2)).thenReturn(dto2);

        // ACT
        Page<PersonDTOV2> result = service.findAll(pageable);

        // ASSERT
        // Confere o conteúdo, a ordem e os metadados da página.
        assertEquals(dtoList, result.getContent());
        assertEquals(2, result.getTotalElements());
        assertEquals(1, result.getTotalPages());
        assertEquals(0, result.getNumber());

        // VERIFY
        verify(repository).findAll(pageable);
        verify(mapper).mapEntityToDto(person1);
        verify(mapper).mapEntityToDto(person2);
        verifyNoMoreInteractions(repository, mapper);
    }

    @Test
    @DisplayName("findAll: quando não há ninguém, devolve uma página vazia sem acionar o mapper")
    void findAll_whenThereIsNobody_returnsEmptyPage() {

        // ARRANGE
        Pageable pageable = PageRequest.of(0, 10);
        Page<Person> emptyPage = new PageImpl<>(List.of(), pageable, 0);

        when(repository.findAll(pageable)).thenReturn(emptyPage);

        // ACT
        Page<PersonDTOV2> result = service.findAll(pageable);

        // ASSERT
        // A página vazia (e não null) é o resultado esperado quando não há pessoas.
        assertNotNull(result);
        assertTrue(result.isEmpty());
        assertEquals(0, result.getTotalElements());
        assertEquals(0, result.getTotalPages());

        // VERIFY
        verify(repository).findAll(pageable);
        verifyNoInteractions(mapper);
    }

    // ========================================================================
    // create
    // ========================================================================

    @Test
    @DisplayName("create: criptografa a senha ANTES de salvar e devolve o DTO do mapper")
    void create_whenPasswordIsProvided_savesEntityWithEncodedPassword() {

        // ARRANGE
        // Fluxo do Service:
        //   InsertDTOV2 --mapper--> Entity --encode(senha)--> save() --mapper--> DTOV2
        Person entity = input.mockEntity(1);
        PersonInsertDTOV2 insertDto = input.mockInsertDTO(1);
        PersonDTOV2 responseDto = input.mockDTO(1);

        when(mapper.mapDtoToEntity(insertDto)).thenReturn(entity);
        when(passwordEncoder.encode(insertDto.getPassword())).thenReturn("senha_hash_teste");
        when(repository.save(entity)).thenReturn(entity);
        when(mapper.mapEntityToDto(entity)).thenReturn(responseDto);

        // ACT
        PersonDTOV2 result = service.create(insertDto);

        // ASSERT
        assertSame(responseDto, result);

        // ArgumentCaptor "captura" o objeto que o Service passou ao repository.save().
        // Sem ele, só saberíamos que encode() foi chamado, mas NÃO que o hash
        // chegou na entidade salva. Se alguém apagasse o person.setPassword(...)
        // do Service, um teste só com verify(encode) continuaria verde. Este não.
        ArgumentCaptor<Person> savedCaptor = ArgumentCaptor.forClass(Person.class);
        verify(repository).save(savedCaptor.capture());
        assertEquals("senha_hash_teste", savedCaptor.getValue().getPassword());

        // VERIFY - ORDEM DAS OPERAÇÕES
        // Regra de segurança: a senha precisa ser criptografada antes de persistir.
        // InOrder falha se save() acontecer antes de encode().
        InOrder order = inOrder(mapper, passwordEncoder, repository);
        order.verify(mapper).mapDtoToEntity(insertDto);
        order.verify(passwordEncoder).encode(insertDto.getPassword());
        order.verify(repository).save(entity);
        order.verify(mapper).mapEntityToDto(entity);
    }

    @Test
    @DisplayName("create: quando a Role vem nula, aplica a Role padrão CLIENT")
    void create_whenRoleIsNull_setsDefaultRoleClient() {

        // ARRANGE
        // Forçamos role = null na entidade devolvida pelo mapper para exercitar o
        // "if (person.getRole() == null)" do Service, que o caminho feliz pode nem tocar.
        Person entity = input.mockEntity(1);
        entity.setRole(null);
        PersonInsertDTOV2 insertDto = input.mockInsertDTO(1);

        when(mapper.mapDtoToEntity(insertDto)).thenReturn(entity);
        when(passwordEncoder.encode(insertDto.getPassword())).thenReturn("hash");
        when(repository.save(entity)).thenReturn(entity);
        when(mapper.mapEntityToDto(entity)).thenReturn(input.mockDTO(1));

        // ACT
        service.create(insertDto);

        // ASSERT
        // Capturamos a entidade que foi salva e conferimos a Role atribuída.
        ArgumentCaptor<Person> savedCaptor = ArgumentCaptor.forClass(Person.class);
        verify(repository).save(savedCaptor.capture());
        assertEquals(PersonRole.CLIENT, savedCaptor.getValue().getRole());
    }

    @Test
    @DisplayName("create: quando a Role já vem preenchida, NÃO sobrescreve com CLIENT")
    void create_whenRoleIsProvided_keepsOriginalRole() {

        // ARRANGE
        // Contraparte do teste anterior: o outro lado do mesmo "if".
        // Sem este teste, um Service que sempre forçasse CLIENT passaria despercebido
        // (e um usuário ADMIN viraria CLIENT).
        Person entity = input.mockEntity(1);
        entity.setRole(PersonRole.ADMIN);
        PersonInsertDTOV2 insertDto = input.mockInsertDTO(1);

        when(mapper.mapDtoToEntity(insertDto)).thenReturn(entity);
        when(passwordEncoder.encode(insertDto.getPassword())).thenReturn("hash");
        when(repository.save(entity)).thenReturn(entity);
        when(mapper.mapEntityToDto(entity)).thenReturn(input.mockDTO(1));

        // ACT
        service.create(insertDto);

        // ASSERT
        ArgumentCaptor<Person> savedCaptor = ArgumentCaptor.forClass(Person.class);
        verify(repository).save(savedCaptor.capture());
        assertEquals(PersonRole.ADMIN, savedCaptor.getValue().getRole());
    }

    @Test
    @DisplayName("create: quando a senha é nula, não chama o PasswordEncoder")
    void create_whenPasswordIsNull_doesNotCallPasswordEncoder() {

        // ARRANGE
        // Exercita o "if (dto.getPassword() != null)" do Service.
        // Guardamos a senha original da entidade para provar que ela não foi alterada.
        Person entity = input.mockEntity(1);
        entity.setPassword(null); // <- Garante que a entidade mapeada reflete a senha nula

        String passwordBefore = entity.getPassword();
        PersonInsertDTOV2 insertDto = input.mockInsertDTO(1);
        insertDto.setPassword(null);

        when(mapper.mapDtoToEntity(insertDto)).thenReturn(entity);
        when(repository.save(entity)).thenReturn(entity);
        when(mapper.mapEntityToDto(entity)).thenReturn(input.mockDTO(1));

        // ACT
        service.create(insertDto);

        // ASSERT / VERIFY
        // never() garante que a chamada NÃO aconteceu nenhuma vez.
        verify(passwordEncoder, never()).encode(any());
        assertEquals(passwordBefore, entity.getPassword());
    }

    // ========================================================================
    // update
    // ========================================================================

    @Test
    @DisplayName("update: busca, aplica o DTO na entidade existente, salva e devolve o DTO")
    void update_whenPersonExists_updatesSavesAndReturnsDto() {

        // ARRANGE
        // updateEntityFromDTO é um método void: um mock de método void já "não faz
        // nada" por padrão, então não precisamos de doNothing().
        Person entity = input.mockEntity(1);
        PersonUpdateDTOV2 updateDto = input.mockUpdateDTO(1);
        PersonDTOV2 responseDto = input.mockDTO(1);

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(repository.save(entity)).thenReturn(entity);
        when(mapper.mapEntityToDto(entity)).thenReturn(responseDto);

        // ACT
        PersonDTOV2 result = service.update(1L, updateDto);

        // ASSERT
        assertSame(responseDto, result);

        // VERIFY - ORDEM
        // O mapper precisa atualizar a entidade ANTES do save, senão salvaríamos
        // os dados antigos.
        InOrder order = inOrder(repository, mapper);
        order.verify(repository).findById(1L);
        order.verify(mapper).updateEntityFromDTO(updateDto, entity);
        order.verify(repository).save(entity);
        order.verify(mapper).mapEntityToDto(entity);
        verifyNoMoreInteractions(repository, mapper);
    }

    @Test
    @DisplayName("update: quando o ID não existe, lança exceção e não salva nada")
    void update_whenPersonDoesNotExist_throwsAndDoesNotSave() {

        // ARRANGE
        PersonUpdateDTOV2 updateDto = input.mockUpdateDTO(1);
        when(repository.findById(1L)).thenReturn(Optional.empty());

        // ACT + ASSERT
        assertThrows(ResourceNotFoundException.class, () -> service.update(1L, updateDto));

        // VERIFY
        // O mais importante do caminho de erro: nenhuma escrita aconteceu.
        verify(repository, never()).save(any());
        verifyNoInteractions(mapper);
    }

    // ========================================================================
    // delete
    // ========================================================================

    @Test
    @DisplayName("delete: busca a entidade e manda o repository removê-la")
    void delete_whenPersonExists_deletesEntity() {

        // ARRANGE
        Person entity = input.mockEntity(1);
        when(repository.findById(1L)).thenReturn(Optional.of(entity));

        // Ensina o mock do BookRepository a retornar false (indicando que não há livros vinculados)
        when(bookRepository.existsByAuthorId(1L)).thenReturn(false);

        // ACT
        service.delete(1L);

        // VERIFY
        InOrder order = inOrder(repository, bookRepository);
        order.verify(repository).findById(1L);
        order.verify(bookRepository).existsByAuthorId(1L);
        order.verify(repository).delete(entity);
        verifyNoMoreInteractions(repository, bookRepository);
    }

    @Test
    @DisplayName("delete: quando o ID não existe, lança exceção e não remove nada")
    void delete_whenPersonDoesNotExist_throwsAndDoesNotDelete() {

        // ARRANGE
        when(repository.findById(1L)).thenReturn(Optional.empty());

        // ACT + ASSERT
        assertThrows(ResourceNotFoundException.class, () -> service.delete(1L));

        // VERIFY
        verify(repository, never()).delete(any());
    }

    @Test
    @DisplayName("delete: pessoa com avatar -> o arquivo só é apagado DEPOIS do commit")
    void delete_whenPersonHasAvatar_deletesFileOnlyAfterCommit() {

        // ARRANGE
        Person entity = input.mockEntity(1);
        entity.setAvatar("foto.png");

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(bookRepository.existsByAuthorId(1L)).thenReturn(false);

        // ACT
        service.delete(1L);

        // ASSERT / VERIFY
        verify(repository).delete(entity);
        // Antes do commit o arquivo ainda existe: se o commit falhar, o banco continua
        // apontando para ele.
        verify(fileStorageService, never()).deleteFile(any());

        simulateCommit();

        verify(fileStorageService).deleteFile("foto.png");
    }

    @Test
    @DisplayName("delete: com rollback o arquivo do avatar é mantido")
    void delete_whenTransactionRollsBack_keepsAvatarFile() {

        // ARRANGE
        Person entity = input.mockEntity(1);
        entity.setAvatar("foto.png");

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(bookRepository.existsByAuthorId(1L)).thenReturn(false);

        // ACT
        service.delete(1L);
        simulateCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);

        // VERIFY
        // A pessoa continua no banco, então o arquivo dela não pode sumir.
        verify(fileStorageService, never()).deleteFile(any());
    }

    @Test
    @DisplayName("delete: autor com livros lança ResourceConflictException e preserva pessoa e arquivo")
    void delete_whenPersonHasBooks_throwsConflictAndKeepsEverything() {

        // ARRANGE
        Person entity = input.mockEntity(1);
        entity.setAvatar("foto.png");

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(bookRepository.existsByAuthorId(1L)).thenReturn(true);

        // ACT + ASSERT
        assertThrows(ResourceConflictException.class, () -> service.delete(1L));

        // VERIFY
        verify(repository, never()).delete(any());
        verifyNoInteractions(fileStorageService);
        // Nenhuma ação "pós-commit" pode ter sido registrada num caminho de erro.
        assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());
    }

    // ========================================================================
    // uploadAvatar
    // ========================================================================

    @Test
    @DisplayName("uploadAvatar: pessoa sem avatar -> grava o arquivo, salva a chave nova e não apaga nada")
    void uploadAvatar_whenPersonHasNoAvatar_storesFileAndSavesNewKey() {

        // ARRANGE
        Person entity = input.mockEntity(1);
        entity.setAvatar(null);
        PersonDTOV2 responseDto = input.mockDTO(1);
        MockMultipartFile file = pngFile();

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(fileStorageService.storeFile(
                file, FileStorageService.IMAGE_EXTENSIONS, MAX_AVATAR_BYTES))
                .thenReturn("novo.png");
        when(repository.save(entity)).thenReturn(entity);
        when(mapper.mapEntityToDto(entity)).thenReturn(responseDto);

        // ACT
        PersonDTOV2 result = service.uploadAvatar(1L, file);
        simulateCommit();

        // ASSERT
        assertSame(responseDto, result);
        assertEquals("novo.png", entity.getAvatar());

        // VERIFY
        // Não havia avatar anterior e o commit foi confirmado: nada a apagar.
        verify(fileStorageService, never()).deleteFile(any());
    }

    @Test
    @DisplayName("uploadAvatar: pessoa com avatar -> só depois do COMMIT apaga o arquivo anterior")
    void uploadAvatar_whenPersonHasAvatar_deletesPreviousFileAfterCommit() {

        // ARRANGE
        Person entity = input.mockEntity(1);
        entity.setAvatar("antigo.png");
        MockMultipartFile file = pngFile();

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(fileStorageService.storeFile(
                file, FileStorageService.IMAGE_EXTENSIONS, MAX_AVATAR_BYTES))
                .thenReturn("novo.png");
        when(repository.save(entity)).thenReturn(entity);
        when(mapper.mapEntityToDto(entity)).thenReturn(input.mockDTO(1));

        // ACT
        service.uploadAvatar(1L, file);

        // VERIFY - ANTES do commit nada foi apagado
        verify(fileStorageService, never()).deleteFile(any());

        simulateCommit();

        // VERIFY - DEPOIS do commit só o arquivo antigo é removido
        assertEquals("novo.png", entity.getAvatar());
        verify(fileStorageService).deleteFile("antigo.png");
        verify(fileStorageService, never()).deleteFile("novo.png");
    }

    @Test
    @DisplayName("uploadAvatar: com ROLLBACK apaga o arquivo novo e mantém o antigo")
    void uploadAvatar_whenTransactionRollsBack_deletesNewFileAndKeepsPrevious() {

        // ARRANGE
        Person entity = input.mockEntity(1);
        entity.setAvatar("antigo.png");
        MockMultipartFile file = pngFile();

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(fileStorageService.storeFile(
                file, FileStorageService.IMAGE_EXTENSIONS, MAX_AVATAR_BYTES))
                .thenReturn("novo.png");
        when(repository.save(entity)).thenReturn(entity);
        when(mapper.mapEntityToDto(entity)).thenReturn(input.mockDTO(1));

        // ACT
        service.uploadAvatar(1L, file);
        simulateCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);

        // VERIFY
        // O banco voltou a apontar para o antigo; o novo ficaria órfão no disco.
        verify(fileStorageService).deleteFile("novo.png");
        verify(fileStorageService, never()).deleteFile("antigo.png");
    }

    @Test
    @DisplayName("uploadAvatar: com resultado incerto (UNKNOWN) NÃO apaga nenhum arquivo")
    void uploadAvatar_whenTransactionOutcomeIsUnknown_deletesNothing() {

        // ARRANGE
        Person entity = input.mockEntity(1);
        entity.setAvatar("antigo.png");
        MockMultipartFile file = pngFile();

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(fileStorageService.storeFile(
                file, FileStorageService.IMAGE_EXTENSIONS, MAX_AVATAR_BYTES))
                .thenReturn("novo.png");
        when(repository.save(entity)).thenReturn(entity);
        when(mapper.mapEntityToDto(entity)).thenReturn(input.mockDTO(1));

        // ACT
        service.uploadAvatar(1L, file);
        simulateCompletion(TransactionSynchronization.STATUS_UNKNOWN);

        // VERIFY
        // Sem saber se o commit valeu, manter os arquivos é mais seguro: um arquivo
        // órfão é menos grave que um banco apontando para um arquivo apagado.
        verify(fileStorageService, never()).deleteFile(any());
    }

    @Test
    @DisplayName("uploadAvatar: se apagar o arquivo antigo falhar, o erro não chega ao cliente")
    void uploadAvatar_whenDeletingPreviousFileFails_doesNotPropagateException() {

        // ARRANGE
        Person entity = input.mockEntity(1);
        entity.setAvatar("antigo.png");
        MockMultipartFile file = pngFile();

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(fileStorageService.storeFile(
                file, FileStorageService.IMAGE_EXTENSIONS, MAX_AVATAR_BYTES))
                .thenReturn("novo.png");
        when(repository.save(entity)).thenReturn(entity);
        when(mapper.mapEntityToDto(entity)).thenReturn(input.mockDTO(1));
        doThrow(new FileStorageException("falha ao excluir", new IOException("disco")))
                .when(fileStorageService).deleteFile("antigo.png");

        // ACT
        service.uploadAvatar(1L, file);

        // ASSERT
        // O upload já foi confirmado no banco; um erro de limpeza só vira log (warn).
        assertDoesNotThrow(this::simulateCommit);
        assertEquals("novo.png", entity.getAvatar());
    }

    @Test
    @DisplayName("uploadAvatar: quando a pessoa não existe, lança exceção sem gravar nenhum arquivo")
    void uploadAvatar_whenPersonDoesNotExist_throwsAndDoesNotStoreFile() {

        // ARRANGE
        when(repository.findById(1L)).thenReturn(Optional.empty());
        MockMultipartFile file = pngFile();

        // ACT + ASSERT
        assertThrows(ResourceNotFoundException.class, () -> service.uploadAvatar(1L, file));

        // VERIFY
        // A busca vem ANTES de gravar: pessoa inexistente não deixa arquivo órfão.
        verifyNoInteractions(fileStorageService);
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("uploadAvatar: arquivo inválido lança exceção, não altera a pessoa e não registra limpeza")
    void uploadAvatar_whenFileIsInvalid_throwsAndDoesNotSave() {

        // ARRANGE
        Person entity = input.mockEntity(1);
        entity.setAvatar("antigo.png");
        MockMultipartFile file = pngFile();

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(fileStorageService.storeFile(
                file, FileStorageService.IMAGE_EXTENSIONS, MAX_AVATAR_BYTES))
                .thenThrow(new InvalidFileException("Arquivo inválido."));

        // ACT + ASSERT
        assertThrows(InvalidFileException.class, () -> service.uploadAvatar(1L, file));

        // VERIFY
        assertEquals("antigo.png", entity.getAvatar());
        verify(repository, never()).save(any());
        assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());
    }

    // ========================================================================
    // getAvatar
    // ========================================================================

    @Test
    @DisplayName("getAvatar: pessoa com avatar -> devolve o Resource do FileStorageService")
    void getAvatar_whenPersonHasAvatar_returnsResourceFromStorage() {

        // ARRANGE
        Person entity = input.mockEntity(1);
        entity.setAvatar("foto.png");
        Resource resource = new ByteArrayResource(new byte[]{1, 2, 3});

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(fileStorageService.loadFileAsResource("foto.png")).thenReturn(resource);

        // ACT
        Resource result = service.getAvatar(1L);

        // ASSERT
        assertSame(resource, result);
    }

    // Um teste só para três valores: null, "" e " " (só espaços) significam "sem avatar".
    @ParameterizedTest(name = "getAvatar: avatar [{0}] -> lança ResourceNotFoundException")
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void getAvatar_whenPersonHasNoAvatar_throwsResourceNotFoundException(String avatar) {

        // ARRANGE
        Person entity = input.mockEntity(1);
        entity.setAvatar(avatar);

        when(repository.findById(1L)).thenReturn(Optional.of(entity));

        // ACT + ASSERT
        assertThrows(ResourceNotFoundException.class, () -> service.getAvatar(1L));

        // VERIFY
        verifyNoInteractions(fileStorageService);
    }

    @Test
    @DisplayName("getAvatar: quando a pessoa não existe, lança ResourceNotFoundException")
    void getAvatar_whenPersonDoesNotExist_throwsResourceNotFoundException() {

        // ARRANGE
        when(repository.findById(1L)).thenReturn(Optional.empty());

        // ACT + ASSERT
        assertThrows(ResourceNotFoundException.class, () -> service.getAvatar(1L));

        // VERIFY
        verifyNoInteractions(fileStorageService);
    }

    // ========================================================================
    // deleteAvatar
    // ========================================================================

    @Test
    @DisplayName("deleteAvatar: limpa a chave, salva e só apaga o arquivo DEPOIS do commit")
    void deleteAvatar_whenPersonHasAvatar_clearsKeyAndDeletesFileAfterCommit() {

        // ARRANGE
        Person entity = input.mockEntity(1);
        entity.setAvatar("foto.png");
        PersonDTOV2 responseDto = input.mockDTO(1);

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(repository.save(entity)).thenReturn(entity);
        when(mapper.mapEntityToDto(entity)).thenReturn(responseDto);

        // ACT
        PersonDTOV2 result = service.deleteAvatar(1L);

        // ASSERT
        assertSame(responseDto, result);
        assertNull(entity.getAvatar());

        // VERIFY - antes do commit o arquivo continua no disco
        verify(fileStorageService, never()).deleteFile(any());

        simulateCommit();

        // VERIFY - depois do commit o arquivo é removido
        verify(fileStorageService).deleteFile("foto.png");
    }

    @Test
    @DisplayName("deleteAvatar: pessoa sem avatar -> nada é apagado do disco")
    void deleteAvatar_whenPersonHasNoAvatar_doesNotTouchStorage() {

        // ARRANGE
        Person entity = input.mockEntity(1);
        entity.setAvatar(null);

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(repository.save(entity)).thenReturn(entity);
        when(mapper.mapEntityToDto(entity)).thenReturn(input.mockDTO(1));

        // ACT
        service.deleteAvatar(1L);
        simulateCommit();

        // ASSERT / VERIFY
        assertNull(entity.getAvatar());
        verifyNoInteractions(fileStorageService);
    }

    @Test
    @DisplayName("deleteAvatar: com rollback o arquivo é mantido")
    void deleteAvatar_whenTransactionRollsBack_keepsFile() {

        // ARRANGE
        Person entity = input.mockEntity(1);
        entity.setAvatar("foto.png");

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(repository.save(entity)).thenReturn(entity);
        when(mapper.mapEntityToDto(entity)).thenReturn(input.mockDTO(1));

        // ACT
        service.deleteAvatar(1L);
        simulateCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);

        // VERIFY
        // O banco voltou a apontar para "foto.png", então o arquivo precisa continuar lá.
        verify(fileStorageService, never()).deleteFile(any());
    }

    @Test
    @DisplayName("deleteAvatar: quando a pessoa não existe, lança exceção e não salva nada")
    void deleteAvatar_whenPersonDoesNotExist_throwsAndDoesNotSave() {

        // ARRANGE
        when(repository.findById(1L)).thenReturn(Optional.empty());

        // ACT + ASSERT
        assertThrows(ResourceNotFoundException.class, () -> service.deleteAvatar(1L));

        // VERIFY
        verify(repository, never()).save(any());
        verifyNoInteractions(fileStorageService, mapper);
    }
}

/*
 * ============================================================================
 * FORA DO ESCOPO DESTE TESTE: HATEOAS, STATUS HTTP E HEADERS
 * ============================================================================
 *
 * Links HATEOAS, códigos de status, headers e content negotiation são
 * responsabilidade do CONTROLLER, não do Service. Eles são testados com
 * @WebMvcTest + MockMvc, que sobem só a camada web e simulam requisições HTTP:
 *
 *   - existe o link rel="self"?
 *   - o href aponta para o recurso correto (ex.: /person/v2/1)?
 *   - GET / POST / PUT / DELETE respondem com o status esperado?
 *
 * Observação: o atributo "type" de um Link HATEOAS é o media type do recurso,
 * e não o verbo HTTP.
 *
 * Divisão de responsabilidades nos testes:
 *
 *   Service    -> regras de negócio            -> JUnit + Mockito (este arquivo)
 *   Controller -> contrato HTTP e links        -> @WebMvcTest + MockMvc
 *   Repository -> consultas e mapeamento JPA   -> @DataJpaTest (ou Testcontainers)
 * ============================================================================
 */