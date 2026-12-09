package com.dinisjovete.restwithspringbootjava.data.dto.email;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Entrada para envio de e-mail.
 * subject e message são opcionais; há valores padrão no EmailConfig.
 * Exemplo de destinatário válido: pessoa@exemplo.com
 */
public record EmailRequestDTO(
        @NotBlank(message = "O destinatário é obrigatório.")
        @Email(message = "Informe um endereço de e-mail válido.")
        @Size(max = 254, message = "O destinatário deve ter no máximo 254 caracteres.")
        String to,

        @Size(max = 200, message = "O assunto deve ter no máximo 200 caracteres.")
        @Pattern(
                regexp = "^[^\\r\\n]*$",
                message = "O assunto não pode conter quebras de linha."
        )
        String subject,

        @Size(max = 10_000, message = "A mensagem deve ter no máximo 10.000 caracteres.")
        String message
) {}