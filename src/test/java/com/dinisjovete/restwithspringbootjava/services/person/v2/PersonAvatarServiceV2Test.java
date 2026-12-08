package com.dinisjovete.restwithspringbootjava.services.person.v2;

import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonDTOV2;
import com.dinisjovete.restwithspringbootjava.data_model.entities.person.v1.Person;
import com.dinisjovete.restwithspringbootjava.exception.project_exception.ResourceNotFoundException;
import com.dinisjovete.restwithspringbootjava.exception.upload.InvalidFileException;
import com.dinisjovete.restwithspringbootjava.mappers.mapperstruct.person.v2.PersonMapper_MapStructV2;
import com.dinisjovete.restwithspringbootjava.mocks.v2.MockPersonV2;
import com.dinisjovete.restwithspringbootjava.repositories.PersonRepository;
import com.dinisjovete.restwithspringbootjava.services.upload_download.FileStorageService;
import com.dinisjovete.restwithspringbootjava.services.upload_download.TransactionalFileCleanup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/*
 * ============================================================================
 * TESTE UNITÁRIO DA CAMADA DE SERVIÇO - PersonAvatarServiceV2
 * ============================================================================
 *
 * O QUE ESTÁ SENDO TESTADO
 * ------------------------
 * Apenas a classe PersonAvatarServiceV2 (enviar, consultar e remover o avatar),
 * isolada das suas dependências:
 *
 *      PersonAvatarServiceV2   <- UNIDADE TESTADA (código real)
 *          |
 *     +----+----------+--------------------+----------------------+
 *     |               |                    |                      |
 *  Repository      Mapper         FileStorageService     TransactionalFileCleanup
 *    (Mock)        (Mock)               (Mock)                   (Mock)
 *
 * O QUE ESTE TESTE PROVA E O QUE FICA DE FORA
 * -------------------------------------------
 * Aqui conferimos as DECISÕES do service: qual chave é salva, qual arquivo é
 * considerado "novo" e qual é o "anterior", e se a limpeza foi PEDIDA ao
 * TransactionalFileCleanup (que é um mock).
 *
 * QUANDO o arquivo é de fato apagado (depois do commit, nunca no rollback, nada
 * em resultado incerto) é responsabilidade do TransactionalFileCleanup e está
 * testado em TransactionalFileCleanupTest. Por isso não precisamos simular
 * transação aqui.
 *
 * Padrão: ARRANGE / ACT / ASSERT (+ VERIFY). Nomes: metodo_quandoCondicao_resultado.
 * ============================================================================
 */
@ExtendWith(MockitoExtension.class)
class PersonAvatarServiceV2Test {

    /*
     * Limite de avatar usado nos testes: 2 MB, o mesmo valor padrão de app.avatar.max-size.
     * O service recebe esse limite como DataSize no construtor e o converte em bytes.
     */
    private static final long MAX_AVATAR_BYTES = 2L * 1024 * 1024;

    /* Fábrica de dados fictícios (ver explicação no PersonServiceV2Test). */
    private MockPersonV2 input;

    /*
     * O service REAL, criado à mão no setUp().
     *
     * Não usamos @InjectMocks porque o construtor recebe um DataSize (o limite do
     * avatar), que não é um mock: o Mockito passaria null e o construtor quebraria
     * com NullPointerException. Com "new", cada dependência fica explícita e o
     * limite é um valor que controlamos.
     */
    private PersonAvatarServiceV2 service;

    @Mock
    private PersonRepository repository;

    @Mock
    private PersonMapper_MapStructV2 mapper;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private TransactionalFileCleanup fileCleanup;

    @BeforeEach
    void setUp() {
        input = new MockPersonV2();

        service = new PersonAvatarServiceV2(
                repository,
                mapper,
                fileStorageService,
                fileCleanup,
                DataSize.ofMegabytes(2)
        );
    }

    /* Imagem fictícia: o FileStorageService é mock, então o conteúdo não é validado. */
    private MockMultipartFile pngFile() {
        return new MockMultipartFile("file", "foto.png", "image/png", new byte[]{1, 2, 3});
    }

    // ========================================================================
    // uploadAvatar
    // ========================================================================

    @Test
    @DisplayName("uploadAvatar: pessoa sem avatar -> grava o arquivo, salva a chave nova e não há arquivo anterior")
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

        // ASSERT
        assertSame(responseDto, result);
        assertEquals("novo.png", entity.getAvatar());

        // VERIFY
        // Sem avatar anterior, o segundo argumento é null (nada a apagar após o commit).
        verify(fileCleanup).replaceOnCommit("novo.png", null);
    }

    @Test
    @DisplayName("uploadAvatar: pessoa com avatar -> troca a chave e pede a limpeza (novo, anterior)")
    void uploadAvatar_whenPersonHasAvatar_replacesKeyAndSchedulesCleanup() {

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

        // ASSERT
        assertEquals("novo.png", entity.getAvatar());

        // VERIFY - ORDEM
        // Busca a pessoa, grava o arquivo, agenda a limpeza e só então salva.
        // A ordem importa: o arquivo precisa existir antes de a chave ir para o banco.
        InOrder order = inOrder(repository, fileStorageService, fileCleanup, mapper);
        order.verify(repository).findById(1L);
        order.verify(fileStorageService).storeFile(
                file, FileStorageService.IMAGE_EXTENSIONS, MAX_AVATAR_BYTES);
        order.verify(fileCleanup).replaceOnCommit("novo.png", "antigo.png");
        order.verify(repository).save(entity);
        order.verify(mapper).mapEntityToDto(entity);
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
        verifyNoInteractions(fileStorageService, fileCleanup);
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("uploadAvatar: arquivo inválido lança exceção, não altera a pessoa e não agenda limpeza")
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
        verifyNoInteractions(fileCleanup);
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
    @DisplayName("deleteAvatar: limpa a chave, salva e pede a exclusão do arquivo")
    void deleteAvatar_whenPersonHasAvatar_clearsKeyAndSchedulesFileDeletion() {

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

        // VERIFY
        // O nome do arquivo é guardado ANTES de a chave ser limpa; por isso a exclusão
        // é pedida com "foto.png", e não com null.
        InOrder order = inOrder(repository, fileCleanup);
        order.verify(repository).save(entity);
        order.verify(fileCleanup).deleteAfterCommit("foto.png");
    }

    @Test
    @DisplayName("deleteAvatar: pessoa sem avatar -> operação idempotente, repassa null ao agendador")
    void deleteAvatar_whenPersonHasNoAvatar_isIdempotent() {

        // ARRANGE
        Person entity = input.mockEntity(1);
        entity.setAvatar(null);

        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(repository.save(entity)).thenReturn(entity);
        when(mapper.mapEntityToDto(entity)).thenReturn(input.mockDTO(1));

        // ACT
        service.deleteAvatar(1L);

        // ASSERT / VERIFY
        // O service não precisa decidir se há arquivo: repassa o valor (null) e o
        // TransactionalFileCleanup ignora nomes vazios (coberto no teste dele).
        assertNull(entity.getAvatar());
        verify(fileCleanup).deleteAfterCommit(null);
        verifyNoInteractions(fileStorageService);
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
        verifyNoInteractions(fileStorageService, fileCleanup, mapper);
    }
}