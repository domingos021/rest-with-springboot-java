package com.dinisjovete.restwithspringbootjava.data.dto.email;

import jakarta.validation.constraints.NotBlank;

// Entrada do e-mail simples. subject e message são opcionais (há padrões no EmailConfig).
public record EmailRequestDTO(
        @NotBlank(message = "O destinatário é obrigatório.")
        String to,
        String subject,
        String message
) {
}