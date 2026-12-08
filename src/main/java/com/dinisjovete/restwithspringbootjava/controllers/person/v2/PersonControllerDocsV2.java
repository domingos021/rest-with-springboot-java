package com.dinisjovete.restwithspringbootjava.controllers.person.v2;

import com.dinisjovete.restwithspringbootjava.config.mediatypes.CustomMediaType;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonDTOV2;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonInsertDTOV2;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonPatchDTOV2;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonUpdateDTOV2;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Pageable;
import org.springframework.hateoas.PagedModel;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/*
 * As anotações de mapeamento e vinculação do Spring MVC
 * (@GetMapping, @RequestParam, @PathVariable, @RequestBody)
 * ficam no Controller.
 *
 * As anotações OpenAPI, como @Parameter, podem ficar nesta interface
 * para documentar os parâmetros da operação.
 */

/*
 * ============================================================================
 * INTERFACE DE DOCUMENTAÇÃO - PersonControllerDocsV2 (v2)
 * ============================================================================
 *
 * RESPONSABILIDADE
 * ----------------
 * Concentrar TODA a documentação Swagger/OpenAPI do PersonControllerV2 (v2).
 * O PersonControllerV2 implementa esta interface e fica só com o que é dele:
 * rotas, formatos, validação, chamada ao Service e links HATEOAS.
 *
 * POR QUE SEPARAR?
 * ----------------
 * As anotações do Swagger (@Operation, @ApiResponse...) ocupavam mais linhas
 * do que a lógica dos métodos. Movendo-as para cá, o Controller volta a mostrar
 * o que importa e a documentação fica num lugar único.
 *
 * O QUE FICA NO CONTROLLER E NÃO PODE VIR PARA CÁ?
 * ------------------------------------------------
 * Tudo que é do Spring MVC e da validação:
 *
 *      @GetMapping, @PostMapping, @PutMapping, @DeleteMapping
 *      @PathVariable, @RequestBody, @Valid
 *
 * O @Valid em especial não pode ser declarado na interface: o Bean Validation
 * proíbe que o método que sobrescreve (o do Controller) altere as regras de
 * validação herdadas do método da interface.
 *
 * Os parâmetros aqui não têm anotação nenhuma: o Spring e o springdoc leem as
 * anotações do método do Controller e usam esta interface só para a documentação.
 *
 * SOBRE O @Tag
 * ------------
 * O @Tag abaixo, no nível da interface, já agrupa todos os endpoints em
 * "People V2". Por isso os @Operation não repetem o atributo "tags".
 * ============================================================================
 */
@Tag(name = "People V2", description = "Endpoints of people management (version 2)") // swagger
public interface PersonControllerDocsV2 {

    /*
     * Declara o método que será implementado pelo Controller.
     *
     * O Swagger utiliza esta assinatura juntamente com as anotações
     * abaixo para gerar a documentação deste endpoint.
     */
    // GET /person/v2/{id}
    @Operation(
            summary = "Find a Person",
            description = "Here we are getting one person by its ID",
            responses = {
                    /*
                     * 200 - sucesso
                     *
                     * Documenta a resposta de sucesso da requisição.
                     *
                     * O bloco content informa ao Swagger que esta resposta pode ser
                     * retornada em JSON, XML ou YAML.
                     *
                     * Durante a execução, quem escolhe qual formato será enviado é o
                     * Spring (Content Negotiation), analisando o cabeçalho HTTP Accept
                     * enviado pelo cliente.
                     *
                     * O Swagger apenas exibe essas opções na documentação.
                     */
                    @ApiResponse(
                            responseCode = "200",
                            description = "Successfully retrieved the person",
                            content = {
                                    @Content(
                                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                                            /*
                                             * Usa a classe PersonDTOV2 como modelo (Schema) da resposta.
                                             * O Swagger lê seus atributos e gera automaticamente a estrutura
                                             * da documentação.
                                             */
                                            schema = @Schema(implementation = PersonDTOV2.class)
                                    ),
                                    @Content(
                                            mediaType = MediaType.APPLICATION_XML_VALUE,
                                            schema = @Schema(implementation = PersonDTOV2.class)
                                    ),
                                    @Content(
                                            mediaType = CustomMediaType.APPLICATION_YAML_VALUE,
                                            schema = @Schema(implementation = PersonDTOV2.class)
                                    )
                            }
                    ),
                    /*
                     * 400 - requisição inválida
                     * Documenta o caso em que o ID da URL não é um número (ex.: /person/v2/abc).
                     */
                    @ApiResponse(
                            responseCode = "400",
                            description = "Invalid ID (not a number)"
                    ),
                    /*
                     * 404 - não encontrado
                     * Documenta o caso em que não existe pessoa com o ID informado.
                     */
                    @ApiResponse(
                            responseCode = "404",
                            description = "Person not found"
                    )
            }
    )
    PersonDTOV2 findById(Long id);


    // GET /person/v2
    @Operation(
            summary = "Find all People",
            description = "Here we are getting a page of people from the people table. "
                    + "Use page, size (max 100) and sort (e.g. lastName,desc) to navigate and order the results",
            responses = {
                    /*
                     * Sem o bloco "content" de propósito: o retorno é um PagedModel
                     * (HATEOAS paginado), e não um array puro de PersonDTOV2. Os itens
                     * vêm dentro de "_embedded", os links de navegação (first, prev,
                     * self, next, last) vêm em "_links" e os dados da página (size,
                     * totalElements, totalPages, number) vêm em "page". Assim o springdoc
                     * monta o schema a partir do tipo de retorno e dos formatos
                     * declarados no "produces" do Controller, em vez de mostrar um
                     * array que a API não devolve de fato.
                     */
                    @ApiResponse(
                            responseCode = "200",
                            description = "Successfully retrieved a page of people, with HATEOAS pagination links (an empty page is returned when there are no records)"
                    ),
                    @ApiResponse(
                            responseCode = "400",
                            description = "Invalid pagination parameters (e.g. sort by a field that does not exist)"
                    )
            }
    )
    /*
     * O Pageable recebe page, size e sort (ex.: ?page=0&size=12&sort=firstName,asc).
     * A paginação de verdade acontece no Controller/Service/Repository; aqui o
     * Pageable só entra na assinatura para ela ficar igual à do Controller.
     * O @ParameterObject (que faz o Swagger mostrar page, size e sort como campos
     * separados) fica no método do Controller, como o restante das anotações dos
     * parâmetros.
     */
    ResponseEntity<PagedModel<PersonDTOV2>> findAll(Pageable pageable);


    // POST /person/v2
    @Operation(
            summary = "Create a Person",
            description = "Here we are creating a new person from the data sent in the request body",
            responses = {
                    @ApiResponse(
                            responseCode = "201",
                            description = "Person successfully created",
                            content = {
                                    @Content(
                                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                                            schema = @Schema(implementation = PersonDTOV2.class)
                                    ),
                                    @Content(
                                            mediaType = MediaType.APPLICATION_XML_VALUE,
                                            schema = @Schema(implementation = PersonDTOV2.class)
                                    ),
                                    @Content(
                                            mediaType = CustomMediaType.APPLICATION_YAML_VALUE,
                                            schema = @Schema(implementation = PersonDTOV2.class)
                                    )
                            }
                    ),
                    @ApiResponse(
                            responseCode = "400",
                            description = "Malformed body or invalid data"
                    ),
                    @ApiResponse(
                            responseCode = "415",
                            description = "Unsupported Content-Type (use JSON, XML or YAML)"
                    )
            }
    )
    ResponseEntity<PersonDTOV2> create(PersonInsertDTOV2 personDTO);


    // PUT /person/v2/{id}
    @Operation(
            summary = "Update a Person",
            description = "Here we are updating an existing person by its ID",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Person successfully updated",
                            content = {
                                    @Content(
                                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                                            schema = @Schema(implementation = PersonDTOV2.class)
                                    ),
                                    @Content(
                                            mediaType = MediaType.APPLICATION_XML_VALUE,
                                            schema = @Schema(implementation = PersonDTOV2.class)
                                    ),
                                    @Content(
                                            mediaType = CustomMediaType.APPLICATION_YAML_VALUE,
                                            schema = @Schema(implementation = PersonDTOV2.class)
                                    )
                            }
                    ),
                    @ApiResponse(
                            responseCode = "400",
                            description = "Malformed body, invalid data or ID that is not a number"
                    ),
                    @ApiResponse(
                            responseCode = "404",
                            description = "Person not found"
                    ),
                    @ApiResponse(
                            responseCode = "415",
                            description = "Unsupported Content-Type (use JSON, XML or YAML)"
                    )
            }
    )
    PersonDTOV2 update(Long id, PersonUpdateDTOV2 personUpdate);

    // PATCH /person/v2/{id}
    @Operation(
            summary = "Patch a Person",
            description = "Here we are partially updating an existing person by its ID",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Person successfully patched",
                            content = {
                                    @Content(
                                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                                            schema = @Schema(implementation = PersonDTOV2.class)
                                    ),
                                    @Content(
                                            mediaType = MediaType.APPLICATION_XML_VALUE,
                                            schema = @Schema(implementation = PersonDTOV2.class)
                                    ),
                                    @Content(
                                            mediaType = CustomMediaType.APPLICATION_YAML_VALUE,
                                            schema = @Schema(implementation = PersonDTOV2.class)
                                    )
                            }
                    ),
                    @ApiResponse(
                            responseCode = "400",
                            description = "Malformed body, invalid data or ID that is not a number"
                    ),
                    @ApiResponse(
                            responseCode = "404",
                            description = "Person not found"
                    ),
                    @ApiResponse(
                            responseCode = "415",
                            description = "Unsupported Content-Type (use JSON, XML or YAML)"
                    )
            }
    )
    PersonDTOV2 patch(Long id, PersonPatchDTOV2 personPatch);

    // POST /person/v2/massCreation
    @Operation(
            summary = "Import People in bulk",
            description = "Here we are creating several people from a CSV or XLSX file. "
                    + "Each data row becomes one person. The import is all or nothing: "
                    + "if any row is invalid, no person is saved",
            responses = {
                    /*
                     * 201 - sucesso
                     *
                     * O retorno é uma LISTA de PersonDTOV2, por isso o schema usa
                     * @ArraySchema: sem ele, o Swagger mostraria um único objeto
                     * em vez de um array.
                     */
                    @ApiResponse(
                            responseCode = "201",
                            description = "People successfully created",
                            content = {
                                    @Content(
                                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                                            array = @ArraySchema(schema = @Schema(implementation = PersonDTOV2.class))
                                    ),
                                    @Content(
                                            mediaType = MediaType.APPLICATION_XML_VALUE,
                                            array = @ArraySchema(schema = @Schema(implementation = PersonDTOV2.class))
                                    ),
                                    @Content(
                                            mediaType = CustomMediaType.APPLICATION_YAML_VALUE,
                                            array = @ArraySchema(schema = @Schema(implementation = PersonDTOV2.class))
                                    )
                            }
                    ),
                    /*
                     * 400 - arquivo inválido
                     * Arquivo vazio, cabeçalho sem as colunas obrigatórias ou linha
                     * com valor inválido (a mensagem informa a linha e a coluna).
                     */
                    @ApiResponse(
                            responseCode = "400",
                            description = "Empty file, missing required columns or invalid row (the message says which row and column)"
                    ),
                    /*
                     * 409 - conflito
                     * E-mail ou CPF do arquivo já cadastrado no banco.
                     */
                    @ApiResponse(
                            responseCode = "409",
                            description = "E-mail or CPF already registered"
                    ),
                    @ApiResponse(
                            responseCode = "400",
                            description = "Unsupported file extension (use .csv or .xlsx)"
                    ),
                    @ApiResponse(
                            responseCode = "415",
                            description = "Content-Type different from multipart/form-data"
                    )
            }
    )
    ResponseEntity<List<PersonDTOV2>> massCreation(
            @Parameter(
                    description = "CSV or XLSX file with the people to import (one person per row)",
                    required = true,
                    schema = @Schema(type = "string", format = "binary")
            )
            MultipartFile file
    );


    // DELETE /person/v2/{id}
    @Operation(
            summary = "Delete a Person",
            description = "Here we are deleting a person by its ID",
            responses = {
                    @ApiResponse(
                            responseCode = "204",
                            description = "Person successfully deleted (no content returned)"
                    ),
                    @ApiResponse(
                            responseCode = "400",
                            description = "Invalid ID (not a number)"
                    ),
                    @ApiResponse(
                            responseCode = "404",
                            description = "Person not found"
                    )
            }
    )
    ResponseEntity<?> delete(Long id);

    // PUT /person/v2/{id}/avatar
    @Operation(
            summary = "Upload or replace a Person avatar",
            description = "Uploads or replaces the image associated with an existing person",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Avatar successfully uploaded or replaced",
                            content = {
                                    @Content(
                                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                                            schema = @Schema(implementation = PersonDTOV2.class)
                                    ),
                                    @Content(
                                            mediaType = MediaType.APPLICATION_XML_VALUE,
                                            schema = @Schema(implementation = PersonDTOV2.class)
                                    ),
                                    @Content(
                                            mediaType = CustomMediaType.APPLICATION_YAML_VALUE,
                                            schema = @Schema(implementation = PersonDTOV2.class)
                                    )
                            }
                    ),
                    @ApiResponse(
                            responseCode = "400",
                            description = "Invalid image or image exceeds the allowed size"
                    ),
                    @ApiResponse(
                            responseCode = "404",
                            description = "Person not found"
                    ),
                    @ApiResponse(
                            responseCode = "415",
                            description = "Unsupported request Content-Type"
                    )
            }
    )
    PersonDTOV2 uploadAvatar(
            Long id,
            @Parameter(
                    description = "Image file to use as the person's avatar",
                    required = true,
                    schema = @Schema(type = "string", format = "binary")
            )
            MultipartFile file
    );

    // GET /person/v2/{id}/avatar
    @Operation(
            summary = "Get a Person avatar",
            description = "Returns the avatar image associated with an existing person",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Avatar image returned successfully",
                            content = {
                                    @Content(
                                            mediaType = "image/jpeg",
                                            schema = @Schema(type = "string", format = "binary")
                                    ),
                                    @Content(
                                            mediaType = "image/png",
                                            schema = @Schema(type = "string", format = "binary")
                                    )
                            }
                    ),
                    @ApiResponse(
                            responseCode = "304",
                            description = "Not modified: the client already has the current avatar (matching If-None-Match / ETag)"
                    ),
                    @ApiResponse(
                            responseCode = "404",
                            description = "Person or avatar not found"
                    )
            }
    )
    ResponseEntity<Resource> getAvatar(Long id);

    // DELETE /person/v2/{id}/avatar
    @Operation(
            summary = "Delete a Person avatar",
            description = "Removes the avatar associated with an existing person. "
                    + "The image file is deleted from storage after the change is saved. "
                    + "If the person has no avatar, nothing changes and 204 is still returned",
            responses = {
                    @ApiResponse(
                            responseCode = "204",
                            description = "Avatar successfully removed (no content returned)"
                    ),
                    @ApiResponse(
                            responseCode = "400",
                            description = "Invalid ID (not a number)"
                    ),
                    @ApiResponse(
                            responseCode = "404",
                            description = "Person not found"
                    )
            }
    )
    ResponseEntity<Void> deleteAvatar(Long id);

}
