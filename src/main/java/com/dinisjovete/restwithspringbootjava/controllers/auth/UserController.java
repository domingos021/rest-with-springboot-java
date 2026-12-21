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
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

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
     * GET /user/v1/me  ->  BUSCAR OS DADOS DO PRÓPRIO USUÁRIO LOGADO
     *
     *      200 OK            dados do usuário do token (corpo: UserDTO com links)
     *      401 Unauthorized  sem login ou token inválido
     *
     * Aberta a qualquer usuário autenticado (ver WebSecurityConfig). O usuário é
     * identificado pelo token (principal.getName() = e-mail, o "username" da
     * entidade User); nenhum id vem do cliente.
     *
     * O Spring escolhe "/me" em vez de "/{id}" porque o caminho literal tem
     * prioridade sobre o que tem variável.
     */
    @Override
    @GetMapping(
            value = "/me",
            produces = {
                    MediaType.APPLICATION_JSON_VALUE,
                    MediaType.APPLICATION_XML_VALUE,
                    CustomMediaType.APPLICATION_YAML_VALUE
            }
    )
    public UserDTO findMe(Principal principal) {
        return assembler.addLinks(service.findByEmail(principal.getName()));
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
    /*
     * Esse metódo retorna um userdto com os dados  do usuario criado e com os links HATEOAS adicionados pelo assembler.
     * O status HTTP é 201 Created, indicando que o recurso foi criado com sucesso.
     * *
     * Porém durando o ato de criação ele usa o inserDto que é o dto de entrada que contém os dados do usuário a ser criado, como email, nome completo, cpf e senha.
     * O @Valid garante que o corpo da requisição seja validado de acordo com as anotações de validação presentes no UserInsertDTO, como @NotBlank, @Email, @Size, etc.
     * O @RequestBody indica que o corpo da requisição deve ser desserializado para um objeto UserInsertDTO.
     * O método service.create(userDTO) chama o serviço de criação de usuário, que realiza as validações de negócio, como verificar se o email ou o CPF já existem, normalizar os dados, gerar o hash da senha e salvar a entidade User no banco de dados.
     * O método assembler.addLinks(createdUser) adiciona os links HATEOAS ao UserDTO criado, como self, update, delete, etc.
     */
    public ResponseEntity<UserDTO> create(@Valid @RequestBody UserInsertDTO userDTO) {
        UserDTO createdUser = service.create(userDTO);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(assembler.addLinks(createdUser));
    }

    /*
     * PUT /user/v1/me  ->  ATUALIZAR OS DADOS DO PRÓPRIO USUÁRIO LOGADO
     *
     * Só o nome completo é editável por aqui (mesmo UserUpdateDTO do PUT /{id}).
     *
     *      200 OK            usuário atualizado
     *      400 Bad Request   corpo inválido
     *      401 Unauthorized  sem login ou token inválido
     *      415 Unsupported Media Type
     *
     * Exemplo de JSON (PUT http://localhost:8080/user/v1/me):
     *
     *      {
     *        "Nome_completo": "Domingos Jovete da Silva"
     *      }
     *
     * Liberada a qualquer usuário autenticado (ver WebSecurityConfig). Como o
     * usuário vem do token e NÃO de um id enviado pelo cliente, ninguém consegue
     * alterar os dados de outra pessoa por esta rota.
     */
    @Override
    @PutMapping(
            value = "/me",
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
    public UserDTO updateMe(
            Principal principal,
            @Valid @RequestBody UserUpdateDTO userUpdate
    ) {
        return assembler.addLinksForMe(service.updateByEmail(principal.getName(), userUpdate));
    }

    /*
     * PUT /user/v1/{id}  ->  ATUALIZAR UM USUÁRIO
     *
     * Só o nome completo é editável por aqui.
     * Restrito a ADMIN (ver WebSecurityConfig). O usuário comum edita os próprios
     * dados por PUT /user/v1/me.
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

    /*
     * DELETE /user/v1/{id}  ->  APAGAR UM USUÁRIO
     *
     * Restrito a ADMIN (ver WebSecurityConfig).
     *
     *      204 No Content  usuário apagado (sem corpo)
     *      400 Bad Request ID que não é número
     *      404 Not Found   ID inexistente
     */
    @Override
    @DeleteMapping(value = "/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}

/*
TESTES
{
  "Email": "comumteste@exemplo.com",
  "Nome_completo": "Usuario Comum Teste",
  "CPF": "390.533.447-05",
  "Senha": "Senha@12345"
}


{
  "Email": "admin@exemplo.com",
  "Nome_completo": "Usuario Admin Teste",
  "CPF": "111.444.777-35",
  "Senha": "Senha@12345"
}
*/

        /*
         * CONSULTAR USUÁRIOS E PERMISSÕES
         *
         * Mostra o ID e o e-mail de cada usuário, junto com o ID e a descrição
         * de cada permissão associada a ele. Use o resultado para conferir os IDs
         * antes de alterar uma associação.
         */

       /*
        SELECT u.id,
        u.email,
        p.id AS id_permission,
        p.description
        FROM users u
        JOIN user_permission up ON up.id_user = u.id
        JOIN permission p ON p.id = up.id_permission
        ORDER BY u.id;


        */

        /*
         * TROCAR UMA PERMISSÃO DO USUÁRIO
         *
         * Este exemplo troca, para o usuário de ID 5, a permissão de ID 3
         * pela permissão de ID 1.
         *
         * SET id_permission = 1: define a nova permissão.
         * WHERE id_user = 5: limita a alteração às associações do usuário 5.
         * AND id_permission = 3: altera somente a associação que atualmente
         *                        aponta para a permissão 3.
         *
         * Confira os IDs com o SELECT acima e ajuste os números antes de executar.
         */
         /*
            UPDATE user_permission
            SET id_permission = 1
            WHERE id_user = 5
            AND id_permission = 3;


            /*
            * Troca a permissão 3 pela permissão 1 para os usuários 5, 8 e 12.

            UPDATE user_permission
            SET id_permission = 1
            WHERE id_permission = 3
            AND id_user IN (5, 8, 12);

          */