package com.dinisjovete.restwithspringbootjava.data.dto.auth.user;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;

/*
 * ============================================================================
 * TÍTULO DA CLASSE: UserInsertDTO
 * ----------------------------------------------------------------------------
 * O QUE ELA FAZ:
 * Representa o contrato de ENTRADA para CADASTRAR um usuário (POST).
 * É o que o cliente envia; a resposta usa o UserDTO.
 *
 * O QUE NÃO ESTÁ AQUI, E POR QUÊ:
 *
 * - id: gerado pelo banco (IDENTITY).
 *
 * - accountNonExpired, accountNonLocked, credentialsNonExpired e enabled:
 *   quem define é o SERVICE, não o cliente. Se o cliente pudesse mandar
 *   "enabled": true ou desbloquear a própria conta, estaríamos entregando uma
 *   decisão de segurança a quem não deve tomá-la.
 *
 * - permissions/roles: o cliente não escolhe as próprias permissões, senão
 *   qualquer um se cadastraria como ADMIN (escalada de privilégio). A
 *   permissão inicial é atribuída pelo service.
 *
 * DADOS SENSÍVEIS:
 * A senha chega aqui em TEXTO PURO (é a única vez que isso acontece). O
 * SERVICE gera o hash antes de salvar; o mapper só copia o valor e a
 * entidade só guarda o que recebe. Por isso esta classe NÃO tem toString():
 * o padrão do Java não imprime os campos, então a senha não vaza em log.
 * Nunca registre este objeto em log.
 *
 * Também não usei @JsonProperty(access = WRITE_ONLY) na senha: este DTO nunca
 * é devolvido pela API, e essa anotação removeria a senha ao serializar o DTO
 * nos testes (RestAssured), quebrando-os.
 * ============================================================================
 */

/*
 * Campos previstos no contrato da API (na ordem do JSON):
 *
 * "Login", "Nome_completo" e "Senha".
 */

@JsonPropertyOrder({
        "Login",
        "Nome_completo",
        "Senha"
})
public class UserInsertDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    // ========================================================================
    // CAMPOS
    // ========================================================================

    // Login. Os limites espelham a coluna (VARCHAR 255).
    // O padrão aceita letras, números e . _ @ - (permite login por e-mail) e
    // proíbe espaços e caracteres de controle, evitando logins confusos como
    // "admin " (com espaço), que parecem iguais a "admin".
    @JsonProperty("Login")
    @NotBlank(message = "O login é obrigatório.")
    @Size(min = 3, max = 255, message = "O login deve ter entre 3 e 255 caracteres.")
    @Pattern(regexp = "^[A-Za-z0-9._@-]+$",
            message = "O login só pode conter letras, números e os símbolos . _ @ -")
    private String userName;

    @JsonProperty("Nome_completo")
    @NotBlank(message = "O nome completo é obrigatório.")
    @Size(max = 255, message = "O nome completo deve ter no máximo 255 caracteres.")
    private String fullName;

    // Senha em texto puro (vira hash no service).
    // Mínimo de 8 caracteres. Máximo de 72 porque o BCrypt só considera os
    // primeiros 72 bytes: acima disso, o restante seria ignorado em silêncio.
    // Sem regras de composição (símbolo, maiúscula...) de propósito:
    // comprimento pesa mais que complexidade imposta.
    @JsonProperty("Senha")
    @NotBlank(message = "A senha é obrigatória.")
    @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres.")
    private String password;

    // ========================================================================
    // CONSTRUTORES
    // ========================================================================

    // Construtor padrão (exigido pelo Jackson e por frameworks de mapeamento)
    public UserInsertDTO() {
    }

    // ========================================================================
    // GETTERS AND SETTERS
    // ========================================================================

    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}

/*
 * Exemplo de JSON de entrada:
 *
 * {
 *   "Login": "domingos",
 *   "Nome_completo": "Domingos Jovete",
 *   "Senha": "minhaSenha123"
 * }
 */
