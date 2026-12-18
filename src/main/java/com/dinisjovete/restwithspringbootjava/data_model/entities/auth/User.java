package com.dinisjovete.restwithspringbootjava.data_model.entities.auth;

import jakarta.persistence.*;
import org.hibernate.Hibernate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * ============================================================================
 * Entidade: User
 * Tabela:   public.users  (migrations V13__Create_Table_Users.sql e
 *           V17__Alter_Table_Users_Email_Cpf.sql)
 * ============================================================================
 * Implementa o contrato {@link UserDetails}, que permite ao Spring Security
 * obter os dados do usuário e verificar se a conta pode autenticar.
 *
 * O Spring Security chama os métodos definidos por esse contrato:
 * <ul>
 *   <li>{@code getUsername()} e {@code getPassword()} fornecem o login e a senha;</li>
 *   <li>{@code getAuthorities()} fornece as permissões do usuário;</li>
 *   <li>{@code isAccountNonExpired()}, {@code isAccountNonLocked()},
 *       {@code isCredentialsNonExpired()} e {@code isEnabled()} informam
 *       se a conta e as credenciais estão válidas.</li>
 * </ul>
 *
 * A anotação {@code @Override} indica que o método implementa ou sobrescreve
 * um método declarado em {@code UserDetails}. Nesta classe, por exemplo,
 * {@code isEnabled()} consulta o atributo {@code enabled} da entidade.
 */
@Entity
@Table(
        name = "users",
        // Unicidade do email (login) e do cpf: espelha as constraints uk_user_email e
        // uk_user_cpf da migration V17.
        // Declarada aqui, no nível da tabela, e NÃO no @Column do atributo, para não repetir a regra.
        // Quem garante a unicidade de fato é o banco (via Flyway); esta anotação serve de documentação.
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_user_email", columnNames = "email"),
                @UniqueConstraint(name = "uk_user_cpf", columnNames = "cpf")
        }
)
public class User implements UserDetails, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /*
     * Passo 1: Chave primária.
     * BIGSERIAL no PostgreSQL = sequência gerenciada pelo próprio banco,
     * por isso usamos IDENTITY (o banco gera o valor no INSERT).
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /*
     * Passo 2: Dados de identificação.
     * email é o "login" usado na autenticação (único no banco).
     * Sempre salvo normalizado (trim e minúsculas) pelo service.
     * A unicidade NÃO é declarada aqui: está no @UniqueConstraint do @Table (uk_user_email).
     */
    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "full_name", length = 255)
    private String fullName;

    /*
     * CPF: somente os 11 dígitos, sem pontos e traço (normalizado pelo service).
     * Opcional (NULL permitido). A unicidade e o formato estão no banco (V17) e a
     * unicidade também no @UniqueConstraint do @Table (uk_user_cpf).
     * Dado pessoal (LGPD): nunca entra no toString() nem em log.
     */
    @Column(name = "cpf", length = 11)
    private String cpf;

    /*
     * Passo 3: Senha.
     * IMPORTANTE: aqui deve ficar SEMPRE o hash (ex.: BCrypt/PBKDF2),
     * nunca a senha em texto puro.
     *
     * Quem gera o hash é o SERVICE, usando o serviço de hash do projeto (o mesmo
     * já usado na camada Person), antes de salvar. O mapper só converte objetos
     * (DTO <-> entidade) e a entidade só guarda o valor que recebe: nenhuma das
     * duas aplica hash. Por isso a senha NÃO entra no toString().
     *
     * Cuidado: nunca devolva a entidade User diretamente em uma resposta da API,
     * senão o hash da senha vai junto no JSON. Sempre use DTO.
     */
    @Column(name = "password", length = 255)
    private String password;

    /*
     * Passo 4: Status da conta (usados pelo Spring Security).
     * Usamos Boolean (wrapper) porque as colunas da migration aceitam NULL.
     * Os métodos isXxx() abaixo tratam o null de forma segura (NULL = false).
     *
     * Atenção: um "new User()" nasce com todos estes campos null, ou seja,
     * com a conta bloqueada. Quem cria o usuário (service) precisa definir
     * explicitamente os quatro status, senão ele não conseguirá logar.
     */
    @Column(name = "account_non_expired")
    private Boolean accountNonExpired;

    @Column(name = "account_non_locked")
    private Boolean accountNonLocked;

    @Column(name = "credentials_non_expired")
    private Boolean credentialsNonExpired;

    @Column(name = "enabled")
    private Boolean enabled;

    /*
     * Passo 5: Permissões.
     * Associação unidirecional muitos para muitos:
     * User conhece Permission, mas Permission não conhece User.
     *
     * EAGER carrega as permissões junto com o usuário, na mesma busca.
     * Isso é necessário porque o Spring Security chama getAuthorities() depois
     * que o UserDetailsService já devolveu o usuário, fora de qualquer
     * transação. Com LAZY e open-in-view=false, esse acesso lançaria
     * LazyInitializationException e o login falharia. Como a tabela de
     * permissões é pequena e o usuário é sempre carregado para autenticar,
     * o custo extra é baixo.
     *
     * Por isso a consulta de autenticação (UserRepository.findByEmail)
     * não precisa de JOIN FETCH nem de @EntityGraph.
     *
     * Se um dia for preciso evitar esse carregamento em consultas que não
     * usam as permissões, a alternativa é voltar para LAZY e usar @EntityGraph
     * (ou JOIN FETCH) na consulta de autenticação.
     *
     * @JoinTable define a tabela de ligação entre User e Permission:
     * - name:               tabela que guarda os pares (usuário, permissão);
     * - joinColumns:        coluna que referencia a chave primária de User;
     * - inverseJoinColumns: coluna que referencia a chave primária de Permission.
     *
     * Nota: com List, o Hibernate apaga e reinsere todas as linhas do usuário
     * em user_permission a cada alteração. Se isso virar problema, trocar por
     * Set<Permission> deixa o Hibernate mexer só na linha afetada.
     */
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "user_permission",
            schema = "public",
            joinColumns = {
                    @JoinColumn(name = "id_user")
            },
            inverseJoinColumns = {
                    @JoinColumn(name = "id_permission")
            }
    )
    // Inicializada para nunca ser null em um User novo (evita NullPointerException).
    private List<Permission> permissions = new ArrayList<>();

    /*
     * Construtor padrão: obrigatório para o JPA/Hibernate.
     */
    public User() {
    }

    /*
     * O cpf não entra no construtor porque é opcional: é preenchido pelo setCpf().
     */
    public User(String email, String fullName, String password,
                Boolean accountNonExpired, Boolean accountNonLocked,
                Boolean credentialsNonExpired, Boolean enabled
    ) {
        this.email = email;
        this.fullName = fullName;
        this.password = password;
        this.accountNonExpired = accountNonExpired;
        this.accountNonLocked = accountNonLocked;
        this.credentialsNonExpired = credentialsNonExpired;
        this.enabled = enabled;
    }

    /**
     * Retorna as descrições das permissões (ex.: "ADMIN", "MANAGER").
     * Se a lista de permissões for nula, retorna uma lista vazia.
     * <p>
     * Como a associação é EAGER, as permissões já vêm carregadas junto com o
     * usuário buscado no banco, então não há risco de LazyInitializationException
     * ao chamar este método.
     */
    public List<String> getRoles() {
        if (permissions == null) {
            return List.of();
        }
        return permissions.stream()
                .map(Permission::getDescription)
                .toList();
    }

    // ==========================================================================
    // Contrato UserDetails (o que o Spring Security lê)
    // ==========================================================================

    /**
     * Retorna as permissões como autoridades usadas pelo Spring Security.
     * Cada elemento de {@code permissions} deve implementar {@link GrantedAuthority}.
     * Se a lista for {@code null}, retorna uma coleção vazia, sem autoridades.
     * <p>
     * A lista devolvida é somente leitura: o Spring Security só consulta as
     * autoridades e não deve alterá-las por aqui.
     */
    @Override// sobrescreve o a interface userDetails
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return permissions == null ? List.of() : Collections.unmodifiableList(permissions);
    }

    @Override
    public String getPassword() {
        return this.password;
    }

    /*
     * No Spring Security, "username" é o login. No nosso modelo é o email.
     */
    @Override
    public String getUsername() {
        return this.email;
    }

    /*
     * Os quatro métodos de status abaixo seguem a mesma regra.
     * Boolean.TRUE.equals(...) evita NullPointerException caso a coluna seja NULL.
     * Decisão de segurança: NULL = false (conta NÃO liberada). É o padrão seguro:
     * na dúvida, o acesso é negado.
     */

    /**
     * Informa se a conta não está expirada.
     * Retorna {@code false} se {@code accountNonExpired} for {@code null}.
     */
    @Override
    public boolean isAccountNonExpired() {
        return Boolean.TRUE.equals(this.accountNonExpired);
    }

    /**
     * Informa se a conta não está bloqueada.
     * Retorna {@code false} se {@code accountNonLocked} for {@code null}.
     */
    @Override
    public boolean isAccountNonLocked() {
        return Boolean.TRUE.equals(this.accountNonLocked);
    }

    /**
     * Informa se as credenciais (senha) não estão expiradas.
     * Retorna {@code false} se {@code credentialsNonExpired} for {@code null}.
     */
    @Override
    public boolean isCredentialsNonExpired() {
        return Boolean.TRUE.equals(this.credentialsNonExpired);
    }

    /**
     * Informa se a conta está habilitada.
     * Retorna {@code false} se {@code enabled} for {@code null}.
     * <p>
     * Atenção: NÃO chame {@code UserDetails.super.isEnabled()} aqui. O método
     * padrão da interface sempre devolve {@code true} e liberaria o login de
     * usuários desabilitados.
     */
    /**
     * Informa se a conta está habilitada.
     *
     * {@code Boolean} é uma classe que pode representar {@code true},
     * {@code false} ou {@code null}. Já {@code boolean}, tipo retornado
     * por este método, só pode ser {@code true} ou {@code false}.
     *
     * {@code Boolean.TRUE} é o objeto que representa {@code true}.
     * O método {@code equals()} compara esse valor com o conteúdo de
     * {@code enabled}, sem precisar desempacotar o {@code Boolean}.
     *
     * Se {@code enabled} for {@code true}, retorna {@code true}.
     * Se for {@code false} ou {@code null}, retorna {@code false}.
     * A comparação não altera o valor do atributo.
     *
     * {@code Boolean.TRUE} nunca é {@code null}; por isso, chamamos
     * {@code equals()} nele para evitar {@code NullPointerException}.
     */
    @Override
    public boolean isEnabled() {
        return Boolean.TRUE.equals(this.enabled);
    }

    // ==========================================================================
    // Getters e setters
    // ==========================================================================

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getCpf() {
        return cpf;
    }

    public void setCpf(String cpf) {
        this.cpf = cpf;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public void setAccountNonExpired(Boolean accountNonExpired) {
        this.accountNonExpired = accountNonExpired;
    }

    public void setAccountNonLocked(Boolean accountNonLocked) {
        this.accountNonLocked = accountNonLocked;
    }

    public void setCredentialsNonExpired(Boolean credentialsNonExpired) {
        this.credentialsNonExpired = credentialsNonExpired;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }

    /*
     * Permissões do usuário. Usado pelo service/mapper para atribuir permissões.
     * Como a associação é EAGER, a lista já vem carregada junto com o usuário
     * buscado no banco.
     */
    public List<Permission> getPermissions() {
        return permissions;
    }

    public void setPermissions(List<Permission> permissions) {
        this.permissions = permissions;
    }

    // ==========================================================================
    // equals / hashCode / toString
    // ==========================================================================

    /*
     * equals pelo id. Se o id é nulo (objeto ainda não salvo),
     * dois objetos só são iguais se forem a mesma instância.
     *
     * Usamos instanceof (e getId()) em vez de getClass() e acesso direto ao
     * campo: assim o equals também funciona com proxies do Hibernate,
     * criados no carregamento lazy.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof User user)) return false;
        return getId() != null && Objects.equals(getId(), user.getId());
    }

    /*
     * hashCode constante por classe, e NÃO baseado no id. Dois motivos:
     * 1) O id é null antes do INSERT e muda depois dele. Um hash baseado no id
     *    mudaria com o objeto dentro de um HashSet/HashMap, e ele "sumiria" da coleção.
     * 2) Em um proxy do Hibernate o campo id pode estar null mesmo com o objeto
     *    existindo, o que deixaria o hashCode inconsistente com o equals.
     * Hibernate.getClass(this) devolve a classe real, mesmo se this for um proxy.
     */
    @Override
    public final int hashCode() {
        return Hibernate.getClass(this).hashCode();
    }

    /*
     * A senha (mesmo em hash) NUNCA entra no toString(): evita vazar
     * credenciais em logs. As permissões também ficam de fora: são uma
     * coleção e deixariam o log longo, e o toString() não deve depender de
     * uma associação com outra tabela.
     * O CPF também fica de fora: é dado pessoal (LGPD) e não deve aparecer em logs.
     */
    @Override
    public String toString() {
        return "User{" +
                "id=" + id +
                ", email='" + email + '\'' +
                ", fullName='" + fullName + '\'' +
                ", enabled=" + enabled +
                '}';
    }
}