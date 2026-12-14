package com.dinisjovete.restwithspringbootjava.data.dto.auth.user;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;

/*
 * ============================================================================
 * TÍTULO DA CLASSE: UserUpdateDTO
 * ----------------------------------------------------------------------------
 * O QUE ELA FAZ:
 * Representa o contrato de ENTRADA para ATUALIZAR um usuário (PUT).
 * Contém SOMENTE o que o usuário pode editar no próprio cadastro comum.
 *
 * O QUE NÃO ESTÁ AQUI, E POR QUÊ:
 *
 * - id: vem pela URL (PUT /user/{id}), nunca pelo corpo.
 *
 * - userName: é a identidade de login. Trocá-lo afeta a autenticação e os
 *   tokens já emitidos; é uma regra específica, não uma edição comum.
 *
 * - password: troca de senha é um fluxo próprio (exige a senha atual e depois
 *   invalida sessões/tokens). Misturá-la aqui permitiria trocar a senha sem
 *   prova de posse da antiga.
 *
 * - enabled e demais flags de conta: ação administrativa (bloquear e
 *   desbloquear), não edição de perfil.
 *
 * - permissions/roles: conceder permissões é ação administrativa, com
 *   autorização própria.
 *
 * Quando esses fluxos surgirem, cada um ganha o seu DTO (por exemplo,
 * ChangePasswordDTO), em vez de engordar este.
 * ============================================================================
 */

/*
 * Campos previstos no contrato da API (na ordem do JSON):
 *
 * "Nome_completo".
 */

@JsonPropertyOrder({
        "Nome_completo"
})
public class UserUpdateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    // ========================================================================
    // CAMPOS
    // ========================================================================

    @JsonProperty("Nome_completo")
    @NotBlank(message = "O nome completo é obrigatório.")
    @Size(max = 255, message = "O nome completo deve ter no máximo 255 caracteres.")
    private String fullName;

    // ========================================================================
    // CONSTRUTORES
    // ========================================================================

    // Construtor padrão (exigido pelo Jackson e por frameworks de mapeamento)
    public UserUpdateDTO() {
    }

    // ========================================================================
    // GETTERS AND SETTERS
    // ========================================================================

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }
}

/*
 * Exemplo de JSON de entrada:
 *
 * {
 *   "Nome_completo": "Domingos Jovete da Silva"
 * }
 */