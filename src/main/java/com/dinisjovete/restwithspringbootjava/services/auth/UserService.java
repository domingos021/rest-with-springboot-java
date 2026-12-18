package com.dinisjovete.restwithspringbootjava.services.auth;

import com.dinisjovete.restwithspringbootjava.data.dto.auth.user.UserDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.user.UserInsertDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.user.UserUpdateDTO;
import com.dinisjovete.restwithspringbootjava.data_model.entities.auth.Permission;
import com.dinisjovete.restwithspringbootjava.data_model.entities.auth.User;
import com.dinisjovete.restwithspringbootjava.exception.ResourceConflictException;
import com.dinisjovete.restwithspringbootjava.exception.project_exception.ResourceNotFoundException;
import com.dinisjovete.restwithspringbootjava.mappers.mapperstruct.auth.UserMapper_MapStruct;
import com.dinisjovete.restwithspringbootjava.repositories.auth.PermissionRepository;
import com.dinisjovete.restwithspringbootjava.repositories.auth.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class UserService {

    private static final Logger logger = LoggerFactory.getLogger(UserService.class);

    private static final String NOT_FOUND_MESSAGE = "Nenhum registro encontrado para este ID!";
    private static final String DEFAULT_PERMISSION = "COMMON_USER"; // ajuste para o nome real

    private final UserRepository repository;
    private final PermissionRepository permissionRepository;
    private final UserMapper_MapStruct mapper;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository repository,
                       PermissionRepository permissionRepository,
                       UserMapper_MapStruct mapper,
                       PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.permissionRepository = permissionRepository;
        this.mapper = mapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public UserDTO findById(Long id) {
        logger.info("Finding one User!");
        return mapper.mapEntityToDto(findUserOrThrow(id));
    }

    @Transactional(readOnly = true)
    public Page<UserDTO> findAll(Pageable pageable) {
        logger.info("Finding all Users with pagination!");
        return repository.findAll(pageable).map(mapper::mapEntityToDto);
    }

    @Transactional
    public UserDTO create(UserInsertDTO dto) {
        logger.info("Creating a new User!");

        // NOVO: normaliza antes de checar duplicidade e de salvar (o mapper copia o valor cru).
        String email = normalizeEmail(dto.getEmail());
        String cpf = normalizeCpf(dto.getCpf());

        if (repository.existsByEmail(email)) {
            throw new ResourceConflictException("E-mail já cadastrado!");
        }
        // NOVO: o CPF é opcional. existsByCpf(null) devolveria true se existir qualquer
        // usuário sem CPF, então só checa quando o CPF foi informado.
        if (cpf != null && repository.existsByCpf(cpf)) {
            throw new ResourceConflictException("CPF já cadastrado!");
        }

        User user = mapper.mapDtoToEntity(dto);

        // NOVO: sobrescreve os valores crus copiados pelo mapper com os normalizados.
        user.setEmail(email);
        user.setCpf(cpf);

        // Sobrescreve a senha em texto puro copiada pelo mapper com o hash.
        user.setPassword(passwordEncoder.encode(dto.getPassword()));

        // new User() nasce com os status null (= conta bloqueada), então o service define os quatro.
        user.setAccountNonExpired(true);
        user.setAccountNonLocked(true);
        user.setCredentialsNonExpired(true);
        user.setEnabled(true);

        // O cliente não escolhe permissões: o service atribui a inicial.
        Permission permission = permissionRepository.findByDescription(DEFAULT_PERMISSION)
                .orElseThrow(() -> new ResourceNotFoundException("Permissão padrão não encontrada!"));
        user.setPermissions(new ArrayList<>(List.of(permission)));

        // NOVO: saveAndFlush envia o INSERT agora, dentro do try. Sem isso, o erro do banco
        // poderia aparecer só no commit, fora do alcance do catch.
        User saved;
        try {
            saved = repository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            // Dois cadastros simultâneos passaram pelas checagens acima e o banco barrou
            // o segundo (uk_user_email ou uk_user_cpf). A mensagem é genérica de propósito.
            throw new ResourceConflictException("E-mail ou CPF já cadastrado!");
        }

        return mapper.mapEntityToDto(saved);
    }

    @Transactional
    public UserDTO update(Long id, UserUpdateDTO dto) {
        logger.info("Updating one User!");

        User entity = findUserOrThrow(id);
        mapper.updateEntityFromDTO(dto, entity);

        return mapper.mapEntityToDto(repository.save(entity));
    }

    private User findUserOrThrow(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MESSAGE));
    }

    // NOVO: e-mail sem espaços nas pontas e em minúsculas, para "Ana@x.com" e
    // "ana@x.com" serem o mesmo login.
    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    // NOVO: CPF só com os 11 dígitos (como fica no banco). Vazio vira null.
    private static String normalizeCpf(String cpf) {
        if (cpf == null) {
            return null;
        }
        String digits = cpf.replaceAll("\\D", "");
        return digits.isEmpty() ? null : digits;
    }
}