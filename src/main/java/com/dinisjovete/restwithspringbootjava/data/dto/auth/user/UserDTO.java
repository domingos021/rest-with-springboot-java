package com.dinisjovete.restwithspringbootjava.data.dto.auth.user;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import org.springframework.hateoas.RepresentationModel;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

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
 * ATENÇÃO AO CONVERTER ENTIDADE -> DTO:
 * "Perfis" vem de User.getRoles(), que lê a associação LAZY de permissões.
 * O mapper precisa rodar dentro de uma transação (ou depois de uma consulta
 * que já tenha carregado as permissões), senão ocorre
 * LazyInitializationException (open-in-view=false).
 * ============================================================================
 */

/*
 * Campos previstos no contrato da API (na ordem de saída do JSON):
 *
 * "ID_usuário", "Login", "Nome_completo", "Habilitado" e "Perfis".
 */

// Campos com valor null não serão enviados no JSON de resposta.
@JsonInclude(JsonInclude.Include.NON_NULL)
// Define a ordem de saída dos campos no JSON (nomes conforme @JsonProperty).
@JsonPropertyOrder({
        "ID_usuário",
        "Login",
        "Nome_completo",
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
    // Exemplo: userName (Java) -> "Login" (JSON)
    @JsonProperty("Login")
    private String userName;

    @JsonProperty("Nome_completo")
    private String fullName;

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
            String userName,
            String fullName,
            boolean enabled,
            List<String> roles
    ) {
        this.id = id;
        this.userName = userName;
        this.fullName = fullName;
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

    @Override
    public String toString() {
        return "UserDTO{" +
                "id=" + id +
                ", userName='" + userName + '\'' +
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
 *   "Login": "domingos",
 *   "Nome_completo": "Domingos Jovete",
 *   "Habilitado": true,
 *   "Perfis": ["ADMIN"]
 * }
 */