package com.dinisjovete.restwithspringbootjava.services.person.v2;

import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonDTOV2;
import com.dinisjovete.restwithspringbootjava.data_model.entities.person.v1.Person;
import com.dinisjovete.restwithspringbootjava.exception.project_exception.ResourceNotFoundException;
import com.dinisjovete.restwithspringbootjava.mappers.mapperstruct.person.v2.PersonMapper_MapStructV2;
import com.dinisjovete.restwithspringbootjava.repositories.PersonRepository;
import com.dinisjovete.restwithspringbootjava.services.upload_download.FileStorageService;
import com.dinisjovete.restwithspringbootjava.services.upload_download.TransactionalFileCleanup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

/*
 * ============================================================================
 * PersonAvatarServiceV2
 * ----------------------------------------------------------------------------
 * Regras de negócio do AVATAR da pessoa (enviar, consultar e remover).
 *
 * Separado do PersonServiceV2 porque envolve armazenamento de arquivos, uma
 * responsabilidade distinta do cadastro. A limpeza dos arquivos acompanha o
 * resultado da transação e é delegada ao TransactionalFileCleanup.
 *
 * O banco guarda apenas a chave (nome do arquivo); o caminho completo é
 * construído pelo FileStorageService quando necessário.
 * ============================================================================
 */
@Service
public class PersonAvatarServiceV2 {

    private static final Logger logger =
            LoggerFactory.getLogger(PersonAvatarServiceV2.class);

    private static final String NOT_FOUND_MESSAGE =
            "Nenhum registro encontrado para este ID!";

    private final PersonRepository repository;
    private final PersonMapper_MapStructV2 mapper;
    private final FileStorageService fileStorageService;
    private final TransactionalFileCleanup fileCleanup;

    /**
     * Tamanho máximo do avatar em bytes, lido de app.avatar.max-size
     * (application.properties; padrão 2MB, sobrescrevível por AVATAR_MAX_SIZE).
     */
    private final long maxAvatarSizeBytes;

    public PersonAvatarServiceV2(
            PersonRepository repository,
            PersonMapper_MapStructV2 mapper,
            FileStorageService fileStorageService,
            TransactionalFileCleanup fileCleanup,
            // O Spring converte textos como "2MB" ou "500KB" em DataSize automaticamente.
            @Value("${app.avatar.max-size}") DataSize maxAvatarSize
    ) {
        this.repository = repository;
        this.mapper = mapper;
        this.fileStorageService = fileStorageService;
        this.fileCleanup = fileCleanup;
        this.maxAvatarSizeBytes = maxAvatarSize.toBytes();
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
     * @throws ResourceNotFoundException se a pessoa não existir
     */
    @Transactional
    public PersonDTOV2 uploadAvatar(Long id, MultipartFile file) {

        logger.info("Uploading Person avatar!");

        Person person = findPersonOrThrow(id);

        // Guarda a chave atual para removê-la somente depois do commit.
        String previousAvatar = person.getAvatar();

        // Valida formato e tamanho e armazena o arquivo.
        // Retorna a chave gerada, que será associada à pessoa no banco.
        String newAvatar = fileStorageService.storeFile(
                file,
                FileStorageService.IMAGE_EXTENSIONS,
                maxAvatarSizeBytes
        );

        person.setAvatar(newAvatar);

        // Rollback remove o arquivo novo; commit remove o anterior, se existir.
        fileCleanup.replaceOnCommit(newAvatar, previousAvatar);

        Person savedPerson = repository.save(person);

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

        logger.info("Loading Person avatar!");

        Person person = findPersonOrThrow(id);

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

        Person person = findPersonOrThrow(id);

        String avatarToDelete = person.getAvatar();

        person.setAvatar(null);
        Person savedPerson = repository.save(person);

        fileCleanup.deleteAfterCommit(avatarToDelete);

        return mapper.mapEntityToDto(savedPerson);
    }

    private Person findPersonOrThrow(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MESSAGE));
    }
}