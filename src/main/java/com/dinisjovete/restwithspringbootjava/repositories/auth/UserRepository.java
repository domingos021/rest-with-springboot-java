package com.dinisjovete.restwithspringbootjava.repositories.auth;

import com.dinisjovete.restwithspringbootjava.data_model.entities.auth.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    /*
     * Busca usada na autenticação. O e-mail é o login.
     * O valor deve chegar já normalizado (trim e minúsculas) pelo service.
     * As permissões vêm junto (EAGER), então não precisa de JOIN FETCH.
     */
    @Query("SELECT u FROM User u WHERE u.email = :email")
    Optional<User> findByEmail(@Param("email") String email);

    // Spring Data gera a consulta pelo nome do método. Não precisa de @Query.
    boolean existsByEmail(String email);

    /*
     * Atenção: só chame este método com um CPF informado e já normalizado
     * (11 dígitos). Com null, a consulta vira "cpf IS NULL" e devolve true
     * se existir qualquer usuário sem CPF.
     */
    boolean existsByCpf(String cpf);
}