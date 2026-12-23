package com.dinisjovete.restwithspringbootjava.data_model.entities.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.Hibernate;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * ============================================================================
 * ENTIDADE: RefreshToken
 * ============================================================================
 *
 * Representa um refresh token emitido para um usuário. Ele serve para obter um
 * novo access token sem pedir e-mail e senha novamente.
 *
 * Mapeamento com o banco (migration V18__Create_Table_Refresh_Token.sql):
 *
 *     CREATE TABLE IF NOT EXISTS public.refresh_token (
 *         id          BIGSERIAL PRIMARY KEY,
 *         id_user     BIGINT       NOT NULL,
 *         token_hash  VARCHAR(64)  NOT NULL,
 *         family_id   UUID         NOT NULL,
 *         expires_at  TIMESTAMPTZ  NOT NULL,
 *         revoked_at  TIMESTAMPTZ  DEFAULT NULL,
 *         created_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
 *
 *         CONSTRAINT uk_refresh_token_hash UNIQUE (token_hash),
 *         CONSTRAINT fk_refresh_token_user FOREIGN KEY (id_user)
 *             REFERENCES public.users (id) ON DELETE CASCADE
 *     );
 *
 * SEGURANÇA: o banco guarda somente o hash (SHA-256) do token, nunca o token
 * original.
 */
@Entity
@Table(name = "refresh_token")
public class RefreshToken implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Chave primária, gerada pelo banco (BIGSERIAL).
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Muitos registros podem estar associados ao mesmo usuário.
     * A relação é carregada apenas quando acessada (LAZY) e é obrigatória.
     * A coluna id_user na tabela deste registro referencia o usuário e não aceita valores nulos.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_user", nullable = false)
    private User user;

    /**
     * Hash SHA-256 do token, em hexadecimal (64 caracteres).
     * A unicidade é garantida pelo banco de dados (uk_refresh_token_hash).
     * Isso impede que o mesmo token seja reutilizado: se já tiver sido usado,
     * o banco rejeita uma nova tentativa de inserção.
     */
    @Column(name = "token_hash", length = 64, nullable = false)
    private String tokenHash;

    /**
     * Identificador que agrupa os tokens de renovação gerados durante a mesma sessão
     * de login. Quando um token antigo é reutilizado, a aplicação pode identificar
     * todos os tokens dessa sessão e revogá-los, encerrando a sessão por segurança.
     */
    @Column(name = "family_id", nullable = false)
    private UUID familyId;

    /**
     * Data e hora em que o token expira.
     */
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /**
     * Data e hora da revogação. NULL significa que ainda não foi revogado.
     */
    @Column(name = "revoked_at")
    private Instant revokedAt;

    /**
     * Data e hora da criação. Não muda depois do INSERT.
     */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * Construtor sem argumentos: obrigatório para o JPA/Hibernate conseguir
     * instanciar a entidade por reflexão.
     */
    public RefreshToken() {
    }

    /*
     * O id é gerado pelo banco e o revokedAt começa nulo. O createdAt é definido
     * aqui: se ficasse nulo, o Hibernate enviaria NULL e o DEFAULT não valeria.
     */
    public RefreshToken(User user, String tokenHash, UUID familyId, Instant expiresAt) {
        this.user = user;
        this.tokenHash = tokenHash;
        this.familyId = familyId;
        this.expiresAt = expiresAt;
        this.createdAt = Instant.now();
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

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public void setTokenHash(String tokenHash) {
        this.tokenHash = tokenHash;
    }

    public UUID getFamilyId() {
        return familyId;
    }

    public void setFamilyId(UUID familyId) {
        this.familyId = familyId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(Instant revokedAt) {
        this.revokedAt = revokedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    // ------------------------------------------------------------------------
    // equals / hashCode (por id)
    // ------------------------------------------------------------------------

    /**
     * Dois tokens são iguais quando têm o mesmo id.
     * Um token ainda não gravado (id nulo) só é igual a si mesmo.
     * Usa getId() em vez do campo direto para funcionar também com proxies do Hibernate.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof RefreshToken other)) {
            return false;
        }
        return getId() != null && Objects.equals(getId(), other.getId());
    }

    /*
     * hashCode constante por classe, e NÃO baseado no id (mesma regra das
     * entidades User e Permission).
     */
    @Override
    public final int hashCode() {
        return Hibernate.getClass(this).hashCode();
    }

    // Sem tokenHash (dado sensível) e sem user (evita carregar a relação LAZY).
    @Override
    public String toString() {
        return "RefreshToken{id=" + id + ", familyId=" + familyId
                + ", expiresAt=" + expiresAt + ", revokedAt=" + revokedAt + "}";
    }
}