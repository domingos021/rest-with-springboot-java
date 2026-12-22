package com.dinisjovete.restwithspringbootjava.repositories.auth.token;

import com.dinisjovete.restwithspringbootjava.data_model.entities.auth.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /*
     * Busca usada na renovação. Recebe o HASH (SHA-256) do token, nunca o token original.
     * Devolve também tokens revogados ou expirados: quem confere isso é o service.
     */
    @Query("SELECT r FROM RefreshToken r WHERE r.tokenHash = :tokenHash")
    Optional<RefreshToken> findByTokenHash(@Param("tokenHash") String tokenHash);

    /*
     * Revoga todos os tokens ainda ativos de uma família (mesmo login).
     * Usado quando um token já revogado é apresentado de novo, sinal de possível roubo.
     * @Modifying é obrigatório porque a consulta é um UPDATE, e não um SELECT.
     * "revokedAt IS NULL" preserva a data dos que já tinham sido revogados.
     * Deve ser chamado dentro de uma transação (@Transactional no service).
     * Devolve a quantidade de tokens revogados.
     */
    @Modifying
    @Query("UPDATE RefreshToken r SET r.revokedAt = :now "
            + "WHERE r.familyId = :familyId AND r.revokedAt IS NULL")
    int revokeFamily(@Param("familyId") UUID familyId, @Param("now") Instant now);
}