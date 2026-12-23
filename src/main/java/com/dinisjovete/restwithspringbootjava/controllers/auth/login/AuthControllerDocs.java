package com.dinisjovete.restwithspringbootjava.controllers.auth.login;

import com.dinisjovete.restwithspringbootjava.config.mediatypes.CustomMediaType;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.login.LoginDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.login.RefreshTokenRequestDTO;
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
            description = "Authenticates a user with e-mail and password and returns a JWT access token "
                    + "and a refresh token. Send the access token in the Authorization header as: Bearer <token>",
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

    // POST /auth/refresh
    @Operation(
            summary = "Refresh tokens",
            description = "Exchanges a valid refresh token for a new access token and a new refresh token. "
                    + "Each refresh token can be used only once.",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Tokens successfully renewed",
                            content = {
                                    @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                            schema = @Schema(implementation = TokenDTO.class)),
                                    @Content(mediaType = MediaType.APPLICATION_XML_VALUE,
                                            schema = @Schema(implementation = TokenDTO.class)),
                                    @Content(mediaType = CustomMediaType.APPLICATION_YAML_VALUE,
                                            schema = @Schema(implementation = TokenDTO.class))
                            }
                    ),
                    @ApiResponse(responseCode = "400", description = "Malformed body or missing refresh token"),
                    @ApiResponse(responseCode = "401", description = "Invalid, expired or already used refresh token"),
                    @ApiResponse(responseCode = "415", description = "Unsupported Content-Type (use JSON, XML or YAML)")
            }
    )
    ResponseEntity<TokenDTO> refresh(RefreshTokenRequestDTO dto);


    // POST /auth/logout
    @Operation(
            summary = "Logout",
            description = "Revokes the refresh token and every token from the same login. "
                    + "Access tokens already issued remain valid until they expire.",
            responses = {
                    @ApiResponse(responseCode = "204", description = "Successfully logged out"),
                    @ApiResponse(responseCode = "400", description = "Malformed body or missing refresh token"),
                    @ApiResponse(responseCode = "415", description = "Unsupported Content-Type (use JSON, XML or YAML)")
            }
    )
    ResponseEntity<Void> logout(RefreshTokenRequestDTO dto);
}