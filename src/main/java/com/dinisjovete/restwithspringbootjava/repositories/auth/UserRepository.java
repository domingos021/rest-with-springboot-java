package com.dinisjovete.restwithspringbootjava.repositories.auth;

import com.dinisjovete.restwithspringbootjava.data_model.entities.auth.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;


/*
 * JpaRepository<T, ID> recebe dois tipos:
 * - T: a entidade gerenciada pelo repositório; neste caso, User.
 * - ID: o tipo do identificador da entidade; neste caso, Long.
 *
 * JpaRepository fornece métodos prontos para operações comuns,
 * como salvar, buscar e excluir registros.
 */
public interface UserRepository extends JpaRepository<User, Long> {

    /*
     * Usado na autenticação (loadUserByUsername) para buscar o usuário pelo login.
     *
     * A consulta usa o atributo da entidade (userName), não o método
     * getUsername() do contrato UserDetails.
     *
     * Se o login não existir, o service pode lançar UsernameNotFoundException
     * em vez de trabalhar com null.
     *
     * As permissões precisam estar carregadas quando getAuthorities() for chamado.
     * Como esta consulta não usa @EntityGraph nem JOIN FETCH, o acesso à associação
     * LAZY pode causar LazyInitializationException se ocorrer depois que a sessão
     * do Hibernate for encerrada.
     */
    @Query("SELECT u FROM User u WHERE u.userName = :userName")
    Optional<User> findByUserName(@Param("userName") String userName);
}