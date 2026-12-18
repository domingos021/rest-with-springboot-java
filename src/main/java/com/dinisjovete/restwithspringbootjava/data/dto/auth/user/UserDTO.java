package com.dinisjovete.restwithspringbootjava.data.dto.auth.user;

import com.dinisjovete.restwithspringbootjava.data.dto.serializer.CpfSerializer;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import org.springframework.hateoas.RepresentationModel;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

// AJUSTE: importe aqui o serializador de CPF que você já usa no PersonDTOV2
// import ...CpfSerializer;

/*
 * ============================================================================
 * TÍTULO DA CLASSE: UserDTO
 * ----------------------------------------------------------------------------
 * O QUE ELA FAZ:
 * Representa o contrato oficial de dados (Data Transfer Object) de RESPOSTA
 * da entidade User (tabela public.users) na camada de API.
 *
 * Representa apenas a CONTA do usuário. Não carrega a entidade Permission
 * inteira: as permissões saem como uma lista simples de descrições
 * (ex.: "ADMIN", "MANAGER").
 *
 * DADOS SENSÍVEIS:
 * A senha (nem em hash) NÃO existe neste DTO, e é essa ausência que garante
 * que ela nunca vaze no JSON: o que não está no DTO não pode sair. As flags
 * internas do Spring Security (accountNonExpired, accountNonLocked,
 * credentialsNonExpired) também ficam de fora: o cliente só precisa saber se
 * a conta está habilitada.
 *
 * O CPF é dado pessoal (LGPD): quando existe, só sai MASCARADO na resposta
 * (serializador no campo), nunca completo.
 *
 * ATENÇÃO AO CONVERTER ENTIDADE -> DTO:
 * "Perfis" vem de User.getRoles(). A associação de permissões é EAGER, então
 * elas já vêm carregadas junto com o usuário buscado no banco, e não há risco
 * de LazyInitializationException ao converter.
 * ============================================================================
 */

/*
 * Campos previstos no contrato da API (na ordem de saída do JSON):
 *
 * "ID_usuário", "Email", "Nome_completo", "CPF", "Habilitado" e "Perfis".
 */

// Campos com valor null não serão enviados no JSON de resposta.
@JsonInclude(JsonInclude.Include.NON_NULL)
// Define a ordem de saída dos campos no JSON (nomes conforme @JsonProperty).
@JsonPropertyOrder({
        "ID_usuário",
        "Email",
        "Nome_completo",
        "CPF",
        "Habilitado",
        "Perfis"
})
// RepresentationModel dá suporte ao HATEOAS para este DTO.
// A configuração dos links é feita no controller ou no assembler.
public class UserDTO extends RepresentationModel<UserDTO>
        implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    // ========================================================================
    // CAMPOS
    // ========================================================================

    // Gerado pelo banco. Só sai na resposta; nunca é aceito de entrada.
    @JsonProperty("ID_usuário")
    private Long id;

    // @JsonProperty separa o nome usado no Java do nome exposto no JSON.
    // Exemplo: email (Java) -> "Email" (JSON). O e-mail é o login do usuário.
    @JsonProperty("Email")
    private String email;

    @JsonProperty("Nome_completo")
    private String fullName;

    // CPF opcional (a coluna aceita NULL). Sai mascarado, nunca completo.
    // Com null, o @JsonInclude(NON_NULL) da classe omite o campo do JSON.
    @JsonProperty("CPF")
    @JsonSerialize(using = CpfSerializer.class) // AJUSTE: nome do seu serializador
    private String cpf;

    // Conta habilitada? A coluna da entidade aceita NULL (Boolean); o mapper
    // deve usar isEnabled() da entidade, que já trata NULL como false.
    @JsonProperty("Habilitado")
    private boolean enabled;

    // Descrições das permissões (ex.: "ADMIN", "MANAGER").
    // Inicializada para nunca ser null (o JSON sempre sai com "Perfis": []).
    @JsonProperty("Perfis")
    private List<String> roles = new ArrayList<>();

    // ========================================================================
    // RELACIONAMENTOS (de propósito, não existem aqui)
    // ========================================================================
    //
    // Este DTO NÃO possui a entidade Permission, a senha nem as flags internas
    // de conta. Quem precisa gerenciar permissões ou bloquear contas faz isso
    // por endpoints administrativos próprios, com DTOs próprios.
    //
    // ========================================================================

    // ========================================================================
    // CONSTRUTORES
    // ========================================================================

    // Construtor padrão (exigido pelo Jackson e por frameworks de mapeamento)
    public UserDTO() {
    }

    // Construtor parametrizado
    public UserDTO(
            Long id,
            String email,
            String fullName,
            String cpf,
            boolean enabled,
            List<String> roles
    ) {
        this.id = id;
        this.email = email;
        this.fullName = fullName;
        this.cpf = cpf;
        this.enabled = enabled;
        this.roles = roles == null ? new ArrayList<>() : roles;
    }

    // ========================================================================
    // GETTERS AND SETTERS
    // ========================================================================

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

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

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public List<String> getRoles() {
        return roles;
    }

    public void setRoles(List<String> roles) {
        this.roles = roles == null ? new ArrayList<>() : roles;
    }

    // ========================================================================
    // EQUALS AND HASHCODE (Baseados no ID único)
    // ========================================================================
    //
    // Dois DTOs são iguais quando representam o mesmo usuário (mesmo ID).
    // Um DTO ainda sem ID (null) só é igual a si mesmo.
    //
    // Os links HATEOAS (herdados de RepresentationModel) ficam de fora de
    // propósito: eles descrevem a apresentação, não a identidade do usuário.
    //
    // ========================================================================

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof UserDTO userDTO)) {
            return false;
        }
        return id != null && Objects.equals(id, userDTO.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    // ========================================================================
    // TO STRING
    // ========================================================================
    // O CPF fica de fora: é dado pessoal (LGPD) e não deve aparecer em logs.

    @Override
    public String toString() {
        return "UserDTO{" +
                "id=" + id +
                ", email='" + email + '\'' +
                ", fullName='" + fullName + '\'' +
                ", enabled=" + enabled +
                ", roles=" + roles +
                '}';
    }
}

/*
 * Exemplo de JSON de resposta:
 *
 * {
 *   "ID_usuário": 1,
 *   "Email": "domingos@exemplo.com",
 *   "Nome_completo": "Domingos Jovete",
 *   "CPF": "***.456.789-**",
 *   "Habilitado": true,
 *   "Perfis": ["ADMIN"]
 * }
 */