package com.dinisjovete.restwithspringbootjava.controllers.uploads_downloads;

import com.dinisjovete.restwithspringbootjava.config.mediatypes.CustomMediaType;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.upload_download.UploadFileResponseDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/*
 * ============================================================================
 * INTERFACE DE DOCUMENTAÇÃO - FileControllerDocs
 * ============================================================================
 *
 * RESPONSABILIDADE
 * ----------------
 * Concentrar toda a documentação Swagger/OpenAPI do FileController.
 * O FileController implementa esta interface e fica com as rotas, os formatos,
 * a chamada ao Service e a montagem da resposta.
 *
 * POR QUE SEPARAR?
 * ----------------
 * As anotações do Swagger (@Operation, @ApiResponse...) ocupam mais linhas
 * do que a lógica dos métodos. Movendo-as para cá, a documentação fica em um
 * lugar único e o Controller mostra com clareza o que faz.
 *
 * O QUE FICA NO CONTROLLER?
 * -------------------------
 * As anotações do Spring MVC:
 *
 *      @PostMapping, @GetMapping
 *      @RequestParam, @PathVariable
 *
 * Os parâmetros aqui não têm essas anotações: o Spring e o springdoc leem as
 * anotações dos métodos do Controller e usam esta interface para a documentação.
 * É das anotações do Controller que o Swagger UI obtém o seletor de arquivos
 * (MultipartFile) nos endpoints de upload.
 *
 * SOBRE O @Tag
 * ------------
 * O @Tag abaixo, no nível da interface, agrupa os endpoints em "File endpoint".
 * Por isso, os @Operation não repetem o atributo "tags".
 *
 * SOBRE OS LIMITES DE TAMANHO (413)
 * ---------------------------------
 * O limite de tamanho vem de spring.servlet.multipart.max-file-size e
 * spring.servlet.multipart.max-request-size (application.properties). Quando
 * um desses limites é ultrapassado, o Spring rejeita a requisição com 413
 * antes mesmo de chegar ao Controller.
 * ============================================================================
 */
@Tag(name = "File endpoint", description = "Endpoints for file upload and download")
public interface FileControllerDocs {

    // POST /file/upload
    @Operation(
            summary = "Upload a file",
            description = "Here we are uploading one file (multipart/form-data). The extension and the real "
                    + "content of the file are validated, the file is saved on the server and the saved name "
                    + "and the download URL are returned",
            responses = {
                    /*
                     * 200 - sucesso
                     *
                     * O bloco content informa ao Swagger que esta resposta pode ser
                     * retornada em JSON, XML ou YAML. Quem escolhe o formato é o Spring
                     * (Content Negotiation), pelo cabeçalho HTTP Accept.
                     */
                    @ApiResponse(
                            responseCode = "200",
                            description = "File successfully uploaded",
                            content = {
                                    @Content(
                                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                                            schema = @Schema(implementation = UploadFileResponseDTO.class)
                                    ),
                                    @Content(
                                            mediaType = MediaType.APPLICATION_XML_VALUE,
                                            schema = @Schema(implementation = UploadFileResponseDTO.class)
                                    ),
                                    @Content(
                                            mediaType = CustomMediaType.APPLICATION_YAML_VALUE,
                                            schema = @Schema(implementation = UploadFileResponseDTO.class)
                                    )
                            }
                    ),
                    /*
                     * 400 - arquivo inválido (InvalidFileException)
                     * Arquivo vazio, extensão não permitida ou conteúdo diferente da extensão.
                     */
                    @ApiResponse(
                            responseCode = "400",
                            description = "Invalid file (empty, extension not allowed or content does not match the extension)"
                    ),
                    @ApiResponse(
                            responseCode = "413",
                            description = "File exceeds the maximum allowed size"
                    ),
                    /*
                     * 500 - falha do servidor (FileStorageException)
                     * Não foi possível ler ou gravar o arquivo no disco.
                     */
                    @ApiResponse(
                            responseCode = "500",
                            description = "Failed to save the file on the server"
                    )
            }
    )
    UploadFileResponseDTO uploadFile(MultipartFile file);

    // POST /file/upload-multiple
    @Operation(
            summary = "Upload multiple files",
            description = "Here we are uploading several files at once (multipart/form-data). Each file goes "
                    + "through the same validation as the single upload, and one response is returned per saved file",
            responses = {
                    /*
                     * 200 - sucesso
                     *
                     * Aqui o retorno é uma lista simples (List) e não um PagedModel,
                     * por isso o schema é declarado como um array de UploadFileResponseDTO.
                     */
                    @ApiResponse(
                            responseCode = "200",
                            description = "Files successfully uploaded",
                            content = {
                                    @Content(
                                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                                            array = @ArraySchema(
                                                    schema = @Schema(implementation = UploadFileResponseDTO.class)
                                            )
                                    ),
                                    @Content(
                                            mediaType = MediaType.APPLICATION_XML_VALUE,
                                            array = @ArraySchema(
                                                    schema = @Schema(implementation = UploadFileResponseDTO.class)
                                            )
                                    ),
                                    @Content(
                                            mediaType = CustomMediaType.APPLICATION_YAML_VALUE,
                                            array = @ArraySchema(
                                                    schema = @Schema(implementation = UploadFileResponseDTO.class)
                                            )
                                    )
                            }
                    ),
                    /*
                     * 400 - arquivo inválido
                     * Se um dos arquivos for inválido, a requisição falha. Os arquivos
                     * anteriores da lista já foram salvos (o envio múltiplo não é atômico).
                     */
                    @ApiResponse(
                            responseCode = "400",
                            description = "At least one file is invalid (empty, extension not allowed or content does not match the extension)"
                    ),
                    @ApiResponse(
                            responseCode = "413",
                            description = "A file or the whole request exceeds the maximum allowed size"
                    ),
                    @ApiResponse(
                            responseCode = "500",
                            description = "Failed to save a file on the server"
                    )
            }
    )
    List<UploadFileResponseDTO> uploadMultipleFiles(MultipartFile[] files);

    // GET /file/download/{fileName}
    @Operation(
            summary = "Download a file",
            description = "Here we are downloading a file by the name returned in the upload",
            responses = {
                    /*
                     * 200 - sucesso
                     *
                     * O retorno é o conteúdo do arquivo, então o schema é binário
                     * (string/binary) em vez de um DTO. O tipo real (PDF, PNG...) é definido
                     * pelo Controller a partir da extensão do arquivo.
                     */
                    @ApiResponse(
                            responseCode = "200",
                            description = "File successfully retrieved",
                            content = @Content(
                                    mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE,
                                    schema = @Schema(type = "string", format = "binary")
                            )
                    ),
                    /*
                     * 400 - nome inválido
                     * Documenta o caso em que o nome tenta sair do diretório de upload.
                     */
                    @ApiResponse(
                            responseCode = "400",
                            description = "Invalid file name"
                    ),
                    /*
                     * 404 - não encontrado (StoredFileNotFoundException)
                     * Documenta o caso em que não existe arquivo com o nome informado.
                     */
                    @ApiResponse(
                            responseCode = "404",
                            description = "File not found"
                    )
            }
    )
    ResponseEntity<Resource> downloadFile(String fileName, HttpServletRequest request);
}