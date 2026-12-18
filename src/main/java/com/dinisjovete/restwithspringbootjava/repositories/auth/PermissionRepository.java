package com.dinisjovete.restwithspringbootjava.repositories.auth;

import com.dinisjovete.restwithspringbootjava.data_model.entities.auth.Permission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PermissionRepository extends JpaRepository<Permission, Long> {

    // Busca a permissão pela descrição (ex.: "COMMON_USER", "ADMIN").
    Optional<Permission> findByDescription(String description);
}