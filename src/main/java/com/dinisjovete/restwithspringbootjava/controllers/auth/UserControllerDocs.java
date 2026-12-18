package com.dinisjovete.restwithspringbootjava.controllers.auth;

import com.dinisjovete.restwithspringbootjava.config.mediatypes.CustomMediaType;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.user.UserDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.user.UserInsertDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.user.UserUpdateDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Pageable;
import org.springframework.hateoas.PagedModel;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/*
 * Concentra a documentação Swagger do UserController. O Controller implementa
 * esta interface e fica só com rotas, validação (@Valid), chamada ao Service
 * e links HATEOAS.
 */
@Tag(name = "Users V1", description = "Endpoints of user account management (version 1)")
public interface UserControllerDocs {

    // GET /user/v1/{id}
    @Operation(
            summary = "Find a User",
            description = "Here we are getting one user by its ID",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Successfully retrieved the user",
                            content = {
                                    @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                            schema = @Schema(implementation = UserDTO.class)),
                                    @Content(mediaType = MediaType.APPLICATION_XML_VALUE,
                                            schema = @Schema(implementation = UserDTO.class)),
                                    @Content(mediaType = CustomMediaType.APPLICATION_YAML_VALUE,
                                            schema = @Schema(implementation = UserDTO.class))
                            }
                    ),
                    @ApiResponse(responseCode = "400", description = "Invalid ID (not a number)"),
                    @ApiResponse(responseCode = "404", description = "User not found")
            }
    )
    UserDTO findById(Long id);

    // GET /user/v1
    @Operation(
            summary = "Find all Users",
            description = "Here we are getting a page of users. "
                    // NOVO: o campo de ordenação padrão agora é email
                    + "Use page, size (max 100) and sort (e.g. email,desc) to navigate and order the results",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Successfully retrieved a page of users, with HATEOAS pagination links (an empty page is returned when there are no records)"
                    ),
                    @ApiResponse(
                            responseCode = "400",
                            description = "Invalid pagination parameters (e.g. sort by a field that does not exist)"
                    )
            }
    )
    ResponseEntity<PagedModel<UserDTO>> findAll(Pageable pageable);

    // POST /user/v1
    @Operation(
            summary = "Create a User",
            // NOVO: cita o e-mail como login e o CPF opcional
            description = "Here we are creating a new user account. The e-mail is the login and the CPF is optional. "
                    + "The password is stored as a hash "
                    + "and the initial permission is assigned by the server",
            responses = {
                    @ApiResponse(
                            responseCode = "201",
                            description = "User successfully created",
                            content = {
                                    @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                            schema = @Schema(implementation = UserDTO.class)),
                                    @Content(mediaType = MediaType.APPLICATION_XML_VALUE,
                                            schema = @Schema(implementation = UserDTO.class)),
                                    @Content(mediaType = CustomMediaType.APPLICATION_YAML_VALUE,
                                            schema = @Schema(implementation = UserDTO.class))
                            }
                    ),
                    @ApiResponse(responseCode = "400", description = "Malformed body or invalid data"),
                    // NOVO: o 409 cobre e-mail e CPF
                    @ApiResponse(responseCode = "409", description = "E-mail or CPF already registered"),
                    @ApiResponse(responseCode = "415", description = "Unsupported Content-Type (use JSON, XML or YAML)")
            }
    )
    ResponseEntity<UserDTO> create(UserInsertDTO userDTO);

    // PUT /user/v1/{id}
    @Operation(
            summary = "Update a User",
            // NOVO: login (e-mail) e CPF não mudam por aqui
            description = "Here we are updating the full name of an existing user by its ID. "
                    + "E-mail (login), CPF, password, permissions and account status are not changed here",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "User successfully updated",
                            content = {
                                    @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                            schema = @Schema(implementation = UserDTO.class)),
                                    @Content(mediaType = MediaType.APPLICATION_XML_VALUE,
                                            schema = @Schema(implementation = UserDTO.class)),
                                    @Content(mediaType = CustomMediaType.APPLICATION_YAML_VALUE,
                                            schema = @Schema(implementation = UserDTO.class))
                            }
                    ),
                    @ApiResponse(responseCode = "400", description = "Malformed body, invalid data or ID that is not a number"),
                    @ApiResponse(responseCode = "404", description = "User not found"),
                    @ApiResponse(responseCode = "415", description = "Unsupported Content-Type (use JSON, XML or YAML)")
            }
    )
    UserDTO update(Long id, UserUpdateDTO userUpdate);
}