package com.dinisjovete.restwithspringbootjava.controllers.auth.login;

import com.dinisjovete.restwithspringbootjava.config.mediatypes.CustomMediaType;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.login.LoginDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.login.RefreshTokenRequestDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.login.TokenDTO;
import com.dinisjovete.restwithspringbootjava.services.auth.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/*
 * POST /auth/signin  ->  LOGIN
 *
 *      200 OK            autenticado (corpo: TokenDTO)
 *      400 Bad Request   corpo malformado ou sem e-mail/senha
 *      401 Unauthorized  e-mail ou senha inválidos
 *
 * Exemplo de JSON (POST http://localhost:8080/auth/signin):
 *
 *      {
 *        "Email": "domingos@exemplo.com",
 *        "Senha": "minhaSenha123"
 *      }
 *
 * POST /auth/refresh  ->  RENOVAÇÃO
 *
 *      200 OK            novo par de tokens (corpo: TokenDTO)
 *      400 Bad Request   corpo malformado ou sem o refresh token
 *      401 Unauthorized  refresh token inválido, expirado ou já usado
 *
 * Exemplo de JSON (POST http://localhost:8080/auth/refresh):
 *
 *      {
 *        "Refresh_token": "token_recebido_no_login"
 *      }
 *
 * POST /auth/logout  ->  LOGOUT
 *
 *      204 No Content    sessão encerrada (sem corpo)
 *      400 Bad Request   corpo malformado ou sem o refresh token
 *
 * Exemplo de JSON (POST http://localhost:8080/auth/logout):
 *
 *      {
 *        "Refresh_token": "token_recebido_no_login_ou_na_renovacao"
 *      }
 */
@RestController
@RequestMapping("/auth")
public class AuthController implements AuthControllerDocs {

    private final AuthService service;

    public AuthController(AuthService service) {
        this.service = service;
    }

    @Override
    @PostMapping(
            value = "/signin",
            consumes = {
                    MediaType.APPLICATION_JSON_VALUE,
                    MediaType.APPLICATION_XML_VALUE,
                    CustomMediaType.APPLICATION_YAML_VALUE
            },
            produces = {
                    MediaType.APPLICATION_JSON_VALUE,
                    MediaType.APPLICATION_XML_VALUE,
                    CustomMediaType.APPLICATION_YAML_VALUE
            }
    )
    public ResponseEntity<TokenDTO> signIn(@Valid @RequestBody LoginDTO loginDTO) {
        return ResponseEntity.ok(service.signIn(loginDTO));
    }

    // Sem @Override: o método ainda não está declarado no AuthControllerDocs.
    @PostMapping(
            value = "/refresh",
            consumes = {
                    MediaType.APPLICATION_JSON_VALUE,
                    MediaType.APPLICATION_XML_VALUE,
                    CustomMediaType.APPLICATION_YAML_VALUE
            },
            produces = {
                    MediaType.APPLICATION_JSON_VALUE,
                    MediaType.APPLICATION_XML_VALUE,
                    CustomMediaType.APPLICATION_YAML_VALUE
            }
    )
    public ResponseEntity<TokenDTO> refresh(@Valid @RequestBody RefreshTokenRequestDTO dto) {
        return ResponseEntity.ok(service.refresh(dto.getRefreshToken()));
    }

    // Sem @Override: o método ainda não está declarado no AuthControllerDocs.
    @PostMapping(
            value = "/logout",
            consumes = {
                    MediaType.APPLICATION_JSON_VALUE,
                    MediaType.APPLICATION_XML_VALUE,
                    CustomMediaType.APPLICATION_YAML_VALUE
            }
    )
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequestDTO dto) {
        service.logout(dto.getRefreshToken());
        return ResponseEntity.noContent().build();
    }
}