package com.dinisjovete.restwithspringbootjava.services.person.v2;

import com.dinisjovete.restwithspringbootjava.csv_excel.file_importer.contract.FileImporter;
import com.dinisjovete.restwithspringbootjava.csv_excel.file_importer.factory.FileImporterFactory;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonDTOV2;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonInsertDTOV2;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonUpdateDTOV2;
import com.dinisjovete.restwithspringbootjava.data_model.entities.enums.PersonRole;
import com.dinisjovete.restwithspringbootjava.data_model.entities.person.v1.Person;
import com.dinisjovete.restwithspringbootjava.exception.ResourceConflictException;
import com.dinisjovete.restwithspringbootjava.exception.excel_csv.InvalidFileContentException;
import com.dinisjovete.restwithspringbootjava.exception.excel_csv.UnsupportedFileFormatException;
import com.dinisjovete.restwithspringbootjava.exception.project_exception.ResourceNotFoundException;
import com.dinisjovete.restwithspringbootjava.mappers.mapperstruct.person.v2.PersonMapper_MapStructV2;
import com.dinisjovete.restwithspringbootjava.mocks.v2.MockPersonV2;
import com.dinisjovete.restwithspringbootjava.repositories.PersonRepository;
import com.dinisjovete.restwithspringbootjava.repositories.book.BookRepository;
import com.dinisjovete.restwithspringbootjava.services.upload_download.TransactionalFileCleanup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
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
 *     +----+-----------+----------------+-------------------+
 *     |                |                |                   |
 *  Repository        Mapper       PasswordEncoder   TransactionalFileCleanup
 *    (Mock)          (Mock)           (Mock)                (Mock)
 *
 * Também é mock a FileImporterFactory (e o FileImporter que ela devolve), usada
 * na importação em massa para escolher entre CSV e XLSX.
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
 *   - delete(): bloquear a remoção de autor com livros e pedir a exclusão do
 *     arquivo do avatar à classe TransactionalFileCleanup (um mock aqui).
 *   - massCreation(): rejeitar arquivo vazio ou sem nome, bloquear e-mail/CPF
 *     duplicado (409) sem salvar nada, ignorar o ID do arquivo (só cria) e
 *     converter falha de leitura em erro de servidor. O parse das linhas
 *     fica nos testes dos importers.
 *
 * Por isso cada método tem o caminho feliz E o caminho de erro/borda.
 *
 *
 * ONDE ESTÃO OS OUTROS TESTES DESTA FUNCIONALIDADE
 * ------------------------------------------------
 *   - Avatar (upload, consulta e remoção) -> PersonAvatarServiceV2Test
 *   - Quando o arquivo é apagado (commit, rollback, resultado incerto)
 *                                         -> TransactionalFileCleanupTest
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
     * O PersonServiceV2 REAL, criado pelo Mockito.
     *
     * Todas as dependências do construtor agora são mocks, então o @InjectMocks
     * consegue montar o service sozinho, passando cada @Mock pelo TIPO.
     * (Antes isso não funcionava: o construtor recebia um DataSize, que não é mock.
     * O limite de tamanho do avatar passou para o PersonAvatarServiceV2.)
     */
    @InjectMocks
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

    /*
     * Mock do agendador de exclusão de arquivos. Aqui só conferimos SE o service
     * pediu a exclusão e com qual nome. QUANDO o arquivo é de fato apagado
     * (depois do commit, nunca no rollback) é testado em TransactionalFileCleanupTest.
     * Como é mock, não precisamos ligar nenhuma transação nestes testes.
     */
    @Mock
    private TransactionalFileCleanup fileCleanup;

    /*
     * Mock da factory que escolhe CSV ou XLSX, e do importer que ela devolve.
     * O parse real das linhas é testado em CsvImporterTest / XlsxImporterTest;
     * aqui só importa o que o service faz com o resultado.
     */
    @Mock
    private FileImporterFactory fileImporterFactory;

    @Mock
    private FileImporter fileImporter;

    /* Captura a lista de pessoas que o service passou ao repository.saveAll(). */
    @Captor
    private ArgumentCaptor<List<Person>> peopleCaptor;

    /* Roda antes de CADA @Test: recria a fábrica de dados. */
    @BeforeEach
    void setUp() {
        input = new MockPersonV2();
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

    /*
     * Não há mais teste de "senha nula" no create: o service sempre criptografa a
     * senha, porque ela é obrigatória (@NotBlank em PersonInsertDTOV2) e a validação
     * do DTO barra a requisição antes de chegar aqui. Esse caso pertence ao teste
     * do Controller/validação, e não à regra de negócio do Service.
     */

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

        // O service sempre repassa o avatar da pessoa (mesmo nulo) ao agendador de
        // exclusão; quem ignora nome vazio é o TransactionalFileCleanup.
        verify(fileCleanup).deleteAfterCommit(entity.getAvatar());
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
        verifyNoInteractions(fileCleanup);
    }

    @Test
    @DisplayName("delete: pessoa com avatar -> remove do banco e DEPOIS agenda a exclusão do arquivo")
    void delete_whenPersonHasAvatar_schedulesFileDeletionAfterRemovingPerson() {

        // ARRANGE
        Person entity = input.mockEntity(1);
        entity.setAvatar("foto.png");

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(bookRepository.existsByAuthorId(1L)).thenReturn(false);

        // ACT
        service.delete(1L);

        // VERIFY
        // A exclusão do arquivo só é AGENDADA depois do delete da pessoa. Se ela fosse
        // agendada antes e o delete falhasse, o service teria pedido a remoção de um
        // arquivo que ainda pertence a alguém. (O "só apaga depois do commit" é
        // garantido e testado no TransactionalFileCleanup.)
        InOrder order = inOrder(repository, fileCleanup);
        order.verify(repository).delete(entity);
        order.verify(fileCleanup).deleteAfterCommit("foto.png");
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
        // Nada foi removido e nenhuma exclusão de arquivo foi agendada num caminho de erro.
        verify(repository, never()).delete(any());
        verifyNoInteractions(fileCleanup);
    }

    // ========================================================================
    // massCreation
    // ========================================================================

    @Test
    @DisplayName("massCreation: arquivo válido -> importa, ignora o ID do arquivo, salva e devolve os DTOs")
    void massCreation_whenFileIsValid_savesPeopleWithoutIdAndReturnsDtos() throws IOException {

        // ARRANGE
        // MockMultipartFile NÃO é mock do Mockito: é um arquivo real, em memória,
        // que o Spring oferece para simular um upload.
        MockMultipartFile file = new MockMultipartFile(
                "file", "pessoas.csv", "text/csv", "conteudo".getBytes());

        PersonDTOV2 importedDto = input.mockDTO(1);
        PersonDTOV2 responseDto = input.mockDTO(1);
        Person entity = input.mockEntity(1); // vem com ID 1, para provar que o service o zera

        when(fileImporterFactory.getFileImporter("pessoas.csv")).thenReturn(fileImporter);
        when(fileImporter.importFile(any())).thenReturn(List.of(importedDto));
        when(repository.existsByEmail(importedDto.getEmail())).thenReturn(false);
        when(repository.existsByCpf(importedDto.getCpf())).thenReturn(false);
        when(mapper.mapDtoToEntity(importedDto)).thenReturn(entity);
        when(repository.saveAll(any())).thenReturn(List.of(entity));
        when(mapper.mapEntityToDto(entity)).thenReturn(responseDto);

        // ACT
        List<PersonDTOV2> result = service.massCreation(file);

        // ASSERT
        assertEquals(List.of(responseDto), result);

        // A importação só CRIA: o ID vindo do arquivo não pode chegar ao banco, senão
        // o saveAll faria um "merge" e poderia sobrescrever uma pessoa existente.
        verify(repository).saveAll(peopleCaptor.capture());
        assertNull(peopleCaptor.getValue().get(0).getId());

        // VERIFY - ORDEM
        // As checagens de duplicidade precisam acontecer ANTES de gravar.
        InOrder order = inOrder(repository);
        order.verify(repository).existsByEmail(importedDto.getEmail());
        order.verify(repository).existsByCpf(importedDto.getCpf());
        order.verify(repository).saveAll(any());
    }

    @Test
    @DisplayName("massCreation: arquivo vazio lança InvalidFileContentException e não aciona ninguém")
    void massCreation_whenFileIsEmpty_throwsInvalidFileContentException() {

        // ARRANGE
        MockMultipartFile emptyFile = new MockMultipartFile(
                "file", "pessoas.csv", "text/csv", new byte[0]);

        // ACT + ASSERT
        assertThrows(InvalidFileContentException.class, () -> service.massCreation(emptyFile));

        // VERIFY
        verifyNoInteractions(fileImporterFactory, repository, mapper);
    }

    @Test
    @DisplayName("massCreation: arquivo sem nome lança UnsupportedFileFormatException")
    void massCreation_whenFileNameIsNull_throwsUnsupportedFileFormatException() {

        // ARRANGE
        // O MockMultipartFile troca nome nulo por "", então aqui usamos um mock do
        // Mockito para conseguir devolver null de verdade.
        MultipartFile file = mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(file.getOriginalFilename()).thenReturn(null);

        // ACT + ASSERT
        assertThrows(UnsupportedFileFormatException.class, () -> service.massCreation(file));

        // VERIFY
        verifyNoInteractions(fileImporterFactory, repository);
    }

    @Test
    @DisplayName("massCreation: e-mail já cadastrado lança ResourceConflictException e não salva nada")
    void massCreation_whenEmailAlreadyExists_throwsConflictAndDoesNotSave() throws IOException {

        // ARRANGE
        MockMultipartFile file = new MockMultipartFile(
                "file", "pessoas.csv", "text/csv", "conteudo".getBytes());
        PersonDTOV2 importedDto = input.mockDTO(1);

        when(fileImporterFactory.getFileImporter("pessoas.csv")).thenReturn(fileImporter);
        when(fileImporter.importFile(any())).thenReturn(List.of(importedDto));
        when(repository.existsByEmail(importedDto.getEmail())).thenReturn(true);

        // ACT + ASSERT
        assertThrows(ResourceConflictException.class, () -> service.massCreation(file));

        // VERIFY
        verify(repository, never()).saveAll(any());
    }

    @Test
    @DisplayName("massCreation: CPF já cadastrado lança ResourceConflictException e não salva nada")
    void massCreation_whenCpfAlreadyExists_throwsConflictAndDoesNotSave() throws IOException {

        // ARRANGE
        MockMultipartFile file = new MockMultipartFile(
                "file", "pessoas.csv", "text/csv", "conteudo".getBytes());
        PersonDTOV2 importedDto = input.mockDTO(1);

        when(fileImporterFactory.getFileImporter("pessoas.csv")).thenReturn(fileImporter);
        when(fileImporter.importFile(any())).thenReturn(List.of(importedDto));
        when(repository.existsByEmail(importedDto.getEmail())).thenReturn(false);
        when(repository.existsByCpf(importedDto.getCpf())).thenReturn(true);

        // ACT + ASSERT
        assertThrows(ResourceConflictException.class, () -> service.massCreation(file));

        // VERIFY
        verify(repository, never()).saveAll(any());
    }

    @Test
    @DisplayName("massCreation: falha de leitura (IOException) vira UncheckedIOException e não salva nada")
    void massCreation_whenImporterThrowsIOException_throwsUncheckedIOException() throws IOException {

        // ARRANGE
        MockMultipartFile file = new MockMultipartFile(
                "file", "pessoas.csv", "text/csv", "conteudo".getBytes());

        when(fileImporterFactory.getFileImporter("pessoas.csv")).thenReturn(fileImporter);
        when(fileImporter.importFile(any())).thenThrow(new IOException("falha de leitura"));

        // ACT + ASSERT
        // Falha de leitura é problema do servidor (500), não do arquivo do usuário.
        assertThrows(UncheckedIOException.class, () -> service.massCreation(file));

        // VERIFY
        verify(repository, never()).saveAll(any());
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