package com.dinisjovete.restwithspringbootjava.data.dto.auth.user;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.br.CPF;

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
 * o padrão do Java não imprime os campos, então a senha (e o CPF, dado
 * pessoal) não vazam em log.
 * Nunca registre este objeto em log.
 *
 * Também não usei @JsonProperty(access = WRITE_ONLY) na senha: este DTO nunca
 * é devolvido pela API, e essa anotação removeria a senha ao serializar o DTO
 * nos testes (RestAssured), quebrando-os.
 *
 * NORMALIZAÇÃO:
 * O e-mail (trim e minúsculas) e o CPF (só os 11 dígitos) chegam do jeito que o
 * cliente digitou. Quem normaliza é o SERVICE, antes de checar duplicidade e
 * salvar. Este DTO só valida o formato.
 * ============================================================================
 */

/*
 * Campos previstos no contrato da API (na ordem do JSON):
 *
 * "Email", "Nome_completo", "CPF" (opcional) e "Senha".
 */

@JsonPropertyOrder({
        "Email",
        "Nome_completo",
        "CPF",
        "Senha"
})
public class UserInsertDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    // ========================================================================
    // CAMPOS
    // ========================================================================

    // E-mail, que é o login do usuário. O limite espelha a coluna (VARCHAR 255).
    // @Email valida o formato; o service normaliza (trim e minúsculas) antes de
    // salvar, para "Ana@x.com" e "ana@x.com" não virarem contas diferentes.
    @JsonProperty("Email")
    @NotBlank(message = "O e-mail é obrigatório.")
    @Size(max = 255, message = "O e-mail deve ter no máximo 255 caracteres.")
    @Email(message = "O e-mail informado não é válido.")
    private String email;

    @JsonProperty("Nome_completo")
    @NotBlank(message = "O nome completo é obrigatório.")
    @Size(max = 255, message = "O nome completo deve ter no máximo 255 caracteres.")
    private String fullName;

    // CPF opcional (a coluna aceita NULL). Se for enviado, precisa ser válido.
    // @CPF confere os dígitos verificadores e aceita com ou sem pontuação; o
    // @Size(max = 14) cobre o formato com pontos e traço (000.000.000-00).
    // O service guarda só os 11 dígitos e transforma CPF vazio em null.
    // Aqui não há máscara: é entrada, e o cliente envia o valor inteiro.
    @JsonProperty("CPF")
    @Size(max = 14, message = "O CPF deve ter no máximo 14 caracteres.")
    @CPF(message = "O CPF informado não é válido.")
    private String cpf;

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

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getCpf() {
        return cpf;
    }

    public void setCpf(String cpf) {
        this.cpf = cpf;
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
 *   "Email": "domingos@exemplo.com",
 *   "Nome_completo": "Domingos Jovete",
 *   "CPF": "123.456.789-09",
 *   "Senha": "minhaSenha123"
 * }
 *
 * O campo "CPF" pode ser omitido.
 */