package com.dinisjovete.restwithspringbootjava.services.auth;

import com.dinisjovete.restwithspringbootjava.repositories.auth.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Locale;

/*
 * Ponte com o Spring Security: dado um login (o e-mail), devolve o usuário (User implementa UserDetails).
 * Fica separada do UserService (cadastro) para evitar dependência circular com o PasswordEncoder.
 */
@Service
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UserRepository userRepository;

    public UserDetailsServiceImpl(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        // NOVO: o e-mail é salvo em minúsculas e sem espaços nas pontas, então a busca
        // normaliza do mesmo jeito. Sem isso, "Ana@x.com" não acharia "ana@x.com".
        String email = username.trim().toLowerCase(Locale.ROOT);

        // NOVO: a mensagem não inclui o e-mail (dado pessoal), para não ir parar em log.
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found!"));
    }
}