package com.dinisjovete.restwithspringbootjava.data_model.entities.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.Hibernate;
import org.springframework.security.core.GrantedAuthority;

import java.io.Serial;
import java.io.Serializable;
import java.util.Objects;

/**
 * ============================================================================
 * ENTIDADE: Permission
 * ============================================================================
 *
 * Representa uma permissão (perfil) que pode ser atribuída a um usuário,
 * por exemplo: ADMIN, MANAGER, COMMON_USER.
 *
 * Mapeamento com o banco (migration V11__Create_Table_Permission.sql):
 *
 *     CREATE TABLE IF NOT EXISTS public.permission (
 *         id          BIGSERIAL PRIMARY KEY,
 *         description VARCHAR(255) DEFAULT NULL
 *     );
 *
 * POR QUE IMPLEMENTA GrantedAuthority?
 * - O Spring Security representa cada "autoridade" de um usuário através da
 *   interface GrantedAuthority. Ao implementá-la, esta entidade pode ser
 *   devolvida diretamente por UserDetails.getAuthorities(), sem precisar de
 *   conversão. O método getAuthority() devolve o texto que o Spring Security
 *   usa nas regras de acesso (ex.: hasAuthority("ADMIN")).
 *
 * POR QUE IMPLEMENTA Serializable?
 * - GrantedAuthority já estende Serializable, pois as autoridades podem ser
 *   guardadas em sessão. Por isso declaramos o serialVersionUID.
 */
@Entity
@Table(name = "permission")
public class Permission implements GrantedAuthority, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Chave primária.
     *
     * GenerationType.IDENTITY delega a geração do valor à coluna do banco.
     * No PostgreSQL, a coluna BIGSERIAL usa uma sequence própria, então o
     * Hibernate não deve gerar o id: ele lê o valor devolvido pelo INSERT.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Nome da permissão (ex.: "ADMIN", "MANAGER", "COMMON_USER").
     * Coluna VARCHAR(255) que aceita NULL, conforme a migration.
     */
    @Column(name = "description", length = 255)
    private String description;

    /**
     * Construtor sem argumentos: obrigatório para o JPA/Hibernate conseguir
     * instanciar a entidade por reflexão.
     */
    public Permission() {
    }

    public Permission(Long id, String description) {
        this.id = id;
        this.description = description;
    }
    // ------------------------------------------------------------------------
    // GrantedAuthority
    // ------------------------------------------------------------------------

    /*
     * As permissões do usuário são carregadas do banco junto com os dados dele.
     * O método getAuthority() retorna a descrição da permissão carregada:
     * "ADMIN", "MANAGER" ou "COMMON_USER".
     *
     * O Spring Security compara esse valor com as regras de
     * authorizeHttpRequests(...) da class(WebSecurityConfig) para decidir quais rotas o usuário pode acessar.
     *
     * Exemplos:
     * - Se getAuthority() retorna "ADMIN" e a regra exige
     *   hasAuthority("ADMIN"), o acesso é permitido.
     *   Neste caso, description contém "ADMIN".
     *
     * - Se getAuthority() retorna "COMMON_USER" e a regra exige
     *   hasAuthority("ADMIN"), o acesso é negado com 403 Forbidden.
     *   Neste caso, description contém "COMMON_USER".
     */
    @Override
    public String getAuthority() {
        return this.description;
    }

    // ------------------------------------------------------------------------
    // Getters e setters
    // ------------------------------------------------------------------------

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    // ------------------------------------------------------------------------
    // equals / hashCode (por id)
    // ------------------------------------------------------------------------

    /**
     * Duas permissões são iguais quando têm o mesmo id.
     * Uma permissão ainda não gravada (id nulo) só é igual a si mesma.
     * Usa getId() em vez do campo direto para funcionar também com proxies do Hibernate.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Permission other)) {
            return false;
        }
        return getId() != null && Objects.equals(getId(), other.getId());
    }

    /*
     * hashCode constante por classe, e NÃO baseado no id (mesma regra da
     * entidade User). O id é null antes do INSERT e muda depois dele; um hash
     * baseado no id mudaria com o objeto dentro de um HashSet/HashMap, e ele
     * "sumiria" da coleção.
     * Hibernate.getClass(this) devolve a classe real, mesmo se this for um proxy.
     */
    @Override
    public final int hashCode() {
        return Hibernate.getClass(this).hashCode();
    }

    @Override
    public String toString() {
        return "Permission{id=" + id + ", description='" + description + "'}";
    }
}