package com.dinisjovete.restwithspringbootjava.services.auth;

import com.dinisjovete.restwithspringbootjava.data.dto.auth.user.UserDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.user.UserInsertDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.user.UserUpdateDTO;
import com.dinisjovete.restwithspringbootjava.data_model.entities.auth.Permission;
import com.dinisjovete.restwithspringbootjava.data_model.entities.auth.PermissionType;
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
    private static final PermissionType DEFAULT_PERMISSION = PermissionType.COMMON_USER; // nome vem do enum PermissionType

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
        //findUserOrThrow(id) => método auxiliar que consulta o Banco e retorna a entidade User ou lança ResourceNotFoundException.
        // o mapper converte a resposta do método  de entidade user para um objeto do tipo dto de resposta antes de enviar para o cliente de volta
        return mapper.mapEntityToDto(findUserOrThrow(id));
    }

    @Transactional(readOnly = true)
    public Page<UserDTO> findAll(Pageable pageable) {
        logger.info("Finding all Users with pagination!");
        /*
        * 1ª- pega o request do controller que uma pageable
        * 2ª- chama o repository.findAll(pageable) que retorna uma Page<User> do banco de dados
        * 3ª- converte cada User para UserDTO usando o mapper.mapEntityToDto
        * 4ª- devolve uma Page<UserDTO> para o controller que vai montar a resposta HATEOAS para o cliente
         */
        return repository.findAll(pageable).map(mapper::mapEntityToDto);
    }

    @Transactional
    public UserDTO create(UserInsertDTO dto) {
        logger.info("Creating a new User!");

        // NOVO: normaliza antes de checar duplicidade e de salvar (o mapper copia o valor cru).
        /*
        Métodos que normalizam(corrige erros) os email e cpf de entrada antes de salvar no banco de dados:
        * normalizeEmail(dto.getEmail()) -> remove espaços nas pontas e converte para minúsculas
        * normalizeCpf(dto.getCpf()) -> remove tudo que não é dígito e retorna
        *========================================================================
        * Ou seja entra no InsertDto vinda do controller, pega a informação do atributo email e cpf, normaliza e
        * depois verifica se já existe no banco de dados, caso exista lança uma exceção de conflito de recurso.
         */
        String email = normalizeEmail(dto.getEmail());
        String cpf = normalizeCpf(dto.getCpf());

        //  verifica se já existe no banco de dados, se sim lança uma exception para o controller que vai devolver um status HTTP 409 Conflict para o cliente.
        // so avança apos garantir que este email não exista no banco dde dados
        if (repository.existsByEmail(email)) {
            throw new ResourceConflictException("E-mail já cadastrado!, por favor cadastre outro email");
        }
        // NOVO: o CPF é opcional. existsByCpf(null) devolveria true se existir qualquer
        // usuário sem CPF, então só checa quando o CPF foi informado.
        if (cpf != null && repository.existsByCpf(cpf)) {
            throw new ResourceConflictException("CPF já cadastrado!, por favor cadastre outro CPF");
        }

        // mapper converte o dto de entrada para uma entidade User, copiando os valores crus (sem normalização) do dto para a entidade.
        User user = mapper.mapDtoToEntity(dto);

        // NOVO: sobrescreve os valores crus copiados pelo mapper com os normalizados.
        user.setEmail(email); //injeta ou seta a informação normalizada do email na entidade user
        user.setCpf(cpf); // injeta ou seta a informação normalizada do cpf na entidade user

        // sobrescreve a senha em texto puro copiada pelo mapper com o hash.
        /*
         *  injeta ou seta na entidade user a senha criptografada usando o passwordEncoder.encode(dto.getPassword()) que gera um hash da senha em texto puro do dto de entrada.
         *  Isso garante que a senha nunca seja armazenada em texto puro no banco de dados
         */
        user.setPassword(passwordEncoder.encode(dto.getPassword()));


        /*
         * Estes quatro status indicam que a conta está apta para o usuário tentar fazer login:
         * não expirou, não está bloqueada, as credenciais não expiraram e está habilitada.
         *
         * Exemplo: se todos estiverem como true, a conta pode ser autenticada, desde que
         * o usuário informe credenciais válidas. Isso não concede permissões de acesso;
         * elas são definidas separadamente, por roles ou permissões associadas ao usuário.
         */
        /*
         * Estes status são verificados durante a autenticação. Se a conta estiver expirada,
         * bloqueada, com as credenciais expiradas ou desabilitada, o login pode ser recusado.
         * Aqui, todos são definidos como true para que esses status não impeçam o login.
         * O usuário ainda precisa informar credenciais válidas, e as permissões são
         * configuradas separadamente.
         */

        // A nova entidade pode iniciar com os status nulos; o serviço define os quatro explicitamente.
        user.setAccountNonExpired(true);       // A conta não está expirada.
        user.setAccountNonLocked(true);        // A conta não está bloqueada.
        user.setCredentialsNonExpired(true);   // As credenciais, como a senha, não estão expiradas.
        user.setEnabled(true);                 // A conta está habilitada para uso.

        // O cliente não escolhe permissões: o service atribui a inicial.
        Permission permission = permissionRepository.findByDescription(DEFAULT_PERMISSION.name())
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
            throw new ResourceConflictException("E-mail ou CPF já cadastrado!, use outro email");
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

    @Transactional
    public void delete(Long id) {
        logger.info("Deleting one User!");

        // findUserOrThrow lança 404 se o id não existir. Ao apagar pela entidade,
        // o Hibernate também remove as linhas do usuário em user_permission.
        repository.delete(findUserOrThrow(id));
    }

    @Transactional(readOnly = true)
    public UserDTO findByEmail(String email) {
        logger.info("Finding the logged-in User!");
        return mapper.mapEntityToDto(findUserByEmailOrThrow(email));
    }

    @Transactional
    public UserDTO updateByEmail(String email, UserUpdateDTO dto) {
        logger.info("Updating the logged-in User!");

        User entity = findUserByEmailOrThrow(email);
        mapper.updateEntityFromDTO(dto, entity);

        return mapper.mapEntityToDto(repository.save(entity));
    }

    /*
    * método auxiliar para evitar repetição de código: busca o usuário pelo ID ou lança ResourceNotFoundException.
    * Ele e responsável por acessar tendo como referencia o ID no banco, se encontrar retornar a propria entidade user
    *  se não ja lança uma exception notFound
    * quem convertera esse objeto para dto de resposta e o mapper no método findById do controller adicionara os links de HATEOAS.
     */
    private User findUserOrThrow(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MESSAGE));
    }

    private User findUserByEmailOrThrow(String email) {
        return repository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado!"));
    }

    // NOVO: e-mail sem espaços nas pontas e em minúsculas, para "Ana@x.com" e
    // "ana@x.com" serem o mesmo login.
    /*
     * Normalizar é padronizar um dado antes de usá-lo, seguindo uma regra definida.
     * Exemplos:
     * 1. E-mail: remover espaços nas pontas e converter para minúsculas.
     *    " Ana@x.com " -> "ana@x.com"
     * 2. Telefone: remover espaços, parênteses e hífens.
     *    "(11) 98765-4321" -> "11987654321"
     * Locale.ROOT define as regras de conversão de maiúsculas para minúsculas de forma independente do idioma do sistema, garantindo consistência em diferentes ambientes.
     */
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