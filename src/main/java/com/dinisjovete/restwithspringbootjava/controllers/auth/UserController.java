package com.dinisjovete.restwithspringbootjava.controllers.auth;

import com.dinisjovete.restwithspringbootjava.config.hateoas.auth.UserHateoasAssembler;
import com.dinisjovete.restwithspringbootjava.config.mediatypes.CustomMediaType;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.user.UserDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.user.UserInsertDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.user.UserUpdateDTO;
import com.dinisjovete.restwithspringbootjava.services.auth.UserService;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedResourcesAssembler;
import org.springframework.data.web.PageableDefault;
import org.springframework.hateoas.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/*
 * ============================================================================
 * CONTROLLER - UserController (v1)
 * ----------------------------------------------------------------------------
 * Traduz HTTP <-> Java: recebe a requisição, valida o formato da entrada,
 * delega ao UserService e devolve a resposta com o status correto e os
 * links HATEOAS. Não contém regra de negócio.
 *
 * A documentação Swagger fica em UserControllerDocs.
 * ============================================================================
 */
@RestController
@RequestMapping("/user/v1")
public class UserController implements UserControllerDocs {

    private final UserService service;
    private final UserHateoasAssembler assembler; // adiciona os links HATEOAS aos DTOs
    private final PagedResourcesAssembler<UserDTO> pagedAssembler; // monta o PagedModel

    public UserController(
            UserService service,
            UserHateoasAssembler assembler,
            PagedResourcesAssembler<UserDTO> pagedAssembler
    ) {
        this.service = service;
        this.assembler = assembler;
        this.pagedAssembler = pagedAssembler;
    }

    /*
     * GET /user/v1/{id}  ->  BUSCAR UM USUÁRIO PELO ID
     *
     *      200 OK          usuário encontrado (corpo: UserDTO com links)
     *      404 Not Found   ID inexistente
     *      400 Bad Request ID que não é número
     */
    @Override
    @GetMapping(
            value = "/{id}",
            produces = {
                    MediaType.APPLICATION_JSON_VALUE,
                    MediaType.APPLICATION_XML_VALUE,
                    CustomMediaType.APPLICATION_YAML_VALUE
            }
    )
    public UserDTO findById(@PathVariable("id") Long id) {
        return assembler.addLinks(service.findById(id));
    }

    /*
     * GET /user/v1  ->  LISTAR USUÁRIOS COM PAGINAÇÃO (com HATEOAS)
     *
     *      GET /user/v1?page=0&size=10&sort=email,asc
     *
     * O tamanho máximo vem de spring.data.web.pageable.max-page-size.
     *
     *      200 OK           sempre (página vazia não é erro)
     *      400 Bad Request  parâmetros inválidos (ex.: sort por campo inexistente)
     */
    @Override
    @GetMapping(
            value = "",
            produces = {
                    MediaType.APPLICATION_JSON_VALUE,
                    MediaType.APPLICATION_XML_VALUE,
                    CustomMediaType.APPLICATION_YAML_VALUE
            }
    )
    public ResponseEntity<PagedModel<UserDTO>> findAll(
            @ParameterObject
            @PageableDefault(
                    page = 0,
                    size = 10,
                    sort = "email",
                    direction = Sort.Direction.ASC
            )
            Pageable pageable
    ) {
        Page<UserDTO> page = service.findAll(pageable);

        // Links de paginação (first, prev, self, next, last) + links de cada item.
        PagedModel<UserDTO> model = pagedAssembler.toModel(page, assembler::addLinks);

        return ResponseEntity.ok(model);
    }

    /*
     * POST /user/v1  ->  CRIAR UM NOVO USUÁRIO
     *
     *      201 Created     usuário criado (corpo: UserDTO com links)
     *      400 Bad Request corpo malformado ou que viola a validação
     *      409 Conflict    e-mail ou CPF já cadastrado
     *      415 Unsupported Media Type
     *
     * Exemplo de JSON (POST http://localhost:8080/user/v1):
     *
     *      {
     *        "Email": "domingos@exemplo.com",
     *        "Nome_completo": "Domingos Jovete",
     *        "CPF": "123.456.789-09",
     *        "Senha": "minhaSenha123"
     *      }
     *
     * O campo "CPF" é opcional.
     */
    @Override
    @PostMapping(
            value = "",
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
    public ResponseEntity<UserDTO> create(@Valid @RequestBody UserInsertDTO userDTO) {
        UserDTO createdUser = service.create(userDTO);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(assembler.addLinks(createdUser));
    }

    /*
     * PUT /user/v1/{id}  ->  ATUALIZAR UM USUÁRIO
     *
     * Só o nome completo é editável por aqui.
     *
     *      200 OK          usuário atualizado
     *      400 Bad Request corpo inválido ou ID que não é número
     *      404 Not Found   ID inexistente
     *      415 Unsupported Media Type
     *
     * Exemplo de JSON (PUT http://localhost:8080/user/v1/1):
     *
     *      {
     *        "Nome_completo": "Domingos Jovete da Silva"
     *      }
     */
    @Override
    @PutMapping(
            value = "/{id}",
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
    public UserDTO update(
            @PathVariable("id") Long id,
            @Valid @RequestBody UserUpdateDTO userUpdate
    ) {
        return assembler.addLinks(service.update(id, userUpdate));
    }
}