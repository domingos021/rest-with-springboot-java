package com.dinisjovete.restwithspringbootjava.controllers.email;

import com.dinisjovete.restwithspringbootjava.config.mediatypes.CustomMediaType;
import com.dinisjovete.restwithspringbootjava.data.dto.email.EmailRequestDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.email.EmailResponseDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

/*
 * ============================================================================
 * INTERFACE DE DOCUMENTAÇÃO - EmailControllerDocs
 * ============================================================================
 *
 * Concentra a documentação Swagger/OpenAPI do EmailController.
 * As anotações do Spring MVC (@PostMapping, @RequestBody, @RequestParam)
 * ficam no Controller.
 *
 * O @Tag agrupa os endpoints em "Email endpoint".
 *
 * Os limites de tamanho (413) vêm de spring.servlet.multipart.*. O provedor de
 * e-mail pode ter um limite menor (o Gmail aceita anexos de até cerca de 25 MB).
 * ============================================================================
 */
@Tag(name = "Email endpoint", description = "Endpoints for sending emails")
public interface EmailControllerDocs {

    // POST /email/v1
    @Operation(
            summary = "Send an email",
            description = "Sends a plain text email to one or more recipients separated by commas",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Email accepted by the mail server",
                            content = {
                                    @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                            schema = @Schema(implementation = EmailResponseDTO.class)),
                                    @Content(mediaType = MediaType.APPLICATION_XML_VALUE,
                                            schema = @Schema(implementation = EmailResponseDTO.class)),
                                    @Content(mediaType = CustomMediaType.APPLICATION_YAML_VALUE,
                                            schema = @Schema(implementation = EmailResponseDTO.class))
                            }
                    ),
                    @ApiResponse(responseCode = "400", description = "Missing recipient or malformed request"),
                    @ApiResponse(responseCode = "500", description = "Failed to send the email")
            }
    )
    EmailResponseDTO sendEmail(EmailRequestDTO request);

    // POST /email/v1/attachment
    @Operation(
            summary = "Send an email with an attachment",
            description = "Sends an email with one file (multipart/form-data). Accepted: jpg, jpeg, png, "
                    + "gif, pdf, txt and csv. The file is stored temporarily and deleted afterwards",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Email accepted by the mail server",
                            content = {
                                    @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                            schema = @Schema(implementation = EmailResponseDTO.class)),
                                    @Content(mediaType = MediaType.APPLICATION_XML_VALUE,
                                            schema = @Schema(implementation = EmailResponseDTO.class)),
                                    @Content(mediaType = CustomMediaType.APPLICATION_YAML_VALUE,
                                            schema = @Schema(implementation = EmailResponseDTO.class))
                            }
                    ),
                    @ApiResponse(responseCode = "400", description = "Missing field or invalid file"),
                    @ApiResponse(responseCode = "413", description = "File exceeds the maximum allowed size"),
                    @ApiResponse(responseCode = "500", description = "Failed to store the file or send the email")
            }
    )
    EmailResponseDTO sendEmailWithAttachment(String to, String subject, String message, MultipartFile file);
}