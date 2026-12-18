package com.dinisjovete.restwithspringbootjava.controllers.auth.login;

import com.dinisjovete.restwithspringbootjava.config.mediatypes.CustomMediaType;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.login.LoginDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.login.TokenDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "Authentication", description = "Endpoints of authentication")
public interface AuthControllerDocs {

    // POST /auth/signin
    @Operation(
            summary = "Sign in",
            // NOVO: o login agora é o e-mail
            description = "Authenticates a user with e-mail and password and returns a JWT access token. "
                    + "Send it in the Authorization header as: Bearer <token>",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Successfully authenticated",
                            content = {
                                    @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                            schema = @Schema(implementation = TokenDTO.class)),
                                    @Content(mediaType = MediaType.APPLICATION_XML_VALUE,
                                            schema = @Schema(implementation = TokenDTO.class)),
                                    @Content(mediaType = CustomMediaType.APPLICATION_YAML_VALUE,
                                            schema = @Schema(implementation = TokenDTO.class))
                            }
                    ),
                    // NOVO: e-mail no lugar de login
                    @ApiResponse(responseCode = "400", description = "Malformed body or missing e-mail/password"),
                    @ApiResponse(responseCode = "401", description = "Invalid e-mail or password"),
                    @ApiResponse(responseCode = "415", description = "Unsupported Content-Type (use JSON, XML or YAML)")
            }
    )
    ResponseEntity<TokenDTO> signIn(LoginDTO loginDTO);
}