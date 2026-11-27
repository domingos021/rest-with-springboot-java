package com.dinisjovete.restwithspringbootjava.data.dto.person.v2;

import com.dinisjovete.restwithspringbootjava.data_model.entities.enums.PersonRole;
import com.fasterxml.jackson.annotation.*;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import org.springframework.hateoas.RepresentationModel;

import java.io.IOException;
import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

/*
 * ============================================================================
 * TÍTULO DA CLASSE: PersonDTOV2
 * ----------------------------------------------------------------------------
 * O QUE ELA FAZ:
 * Representa o contrato oficial de dados (Data Transfer Object) da entidade
 * Person na camada de API (Versão 2).
 *
 * Representa apenas o CADASTRO da pessoa. Não carrega livros, pedidos nem
 * produtos: esses dados pertencem a outros contextos (Book, Order, Product)
 * e são expostos pelos DTOs e endpoints próprios de cada um.
 *
 * Inclui novos campos adicionados na evolução do sistema, como birthDate,
 * phone e avatar.
 *
 * DADOS SENSÍVEIS:
 * CPF e e-mail saem MASCARADOS no JSON de resposta (serialização apenas) e
 * ficam fora do toString(). Por isso este DTO deve ser usado como RESPOSTA:
 * se um cliente devolver o JSON recebido num PUT, o valor mascarado chegaria
 * à camada de serviço. Para entrada de dados, prefira um DTO de requisição.
 * ============================================================================
 */

/*
 * Campos previstos no contrato da API (na ordem de saída do JSON):
 *
 * "ID_usuário", "Nome", "Sobrenome", "Data_nascimento", "CPF",
 * "Telefone", "Email", "Endereço", "Género", "Perfil" e "Avatar".
 *
 * Situação atual de cada campo ainda em evolução:
 *
 * - Data_nascimento e Telefone já existem no banco físico, adicionados por
 *   migrations, mas ainda não são referenciados pela entidade nem têm lógica
 *   implementada na aplicação.
 *
 * - Perfil ainda não existe no banco nem na entidade. Está listado na ordem
 *   apenas para reservar sua posição no contrato; enquanto o campo "role"
 *   estiver com @JsonIgnore, o Jackson simplesmente o ignora.
 *
 * - Avatar ainda não é uma coluna referenciada pela entidade. Quando
 *   disponível, é exposto como URL opcional (omitido se null) e o assembler
 *   HATEOAS adiciona o link correspondente com base em "avatarAvailable".
 */

// Campos com valor null não serão enviados no JSON de resposta.
@JsonInclude(JsonInclude.Include.NON_NULL)
// Define a ordem de saída dos campos no JSON (nomes conforme @JsonProperty).
@JsonPropertyOrder({
        "ID_usuário",
        "Nome",
        "Sobrenome",
        "Data_nascimento",
        "CPF",
        "Telefone",
        "Email",
        "Endereço",
        "Género",
        "Perfil",
        "Avatar"
})
// RepresentationModel dá suporte ao HATEOAS para este DTO.
// A configuração dos links é feita no controller ou no assembler.
public class PersonDTOV2 extends RepresentationModel<PersonDTOV2>
        implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    // ========================================================================
    // CAMPOS
    // ========================================================================

    @JsonProperty("ID_usuário")
    private Long id;

    // @JsonProperty separa o nome usado no Java do nome exposto no JSON.
    // Exemplo: firstName (Java) -> "Nome" (JSON)
    @JsonProperty("Nome")
    private String firstName;

    @JsonProperty("Sobrenome")
    private String lastName;

    // Data formatada como "dd/MM/yyyy" no JSON (ex.: 15/05/1990).
    @JsonProperty("Data_nascimento")
    @JsonFormat(pattern = "dd/MM/yyyy")
    private LocalDate birthDate;

    @JsonProperty("CPF")
    @JsonSerialize(using = CpfMaskSerializer.class)
    private String cpf; // Sai mascarado no JSON (ex.: 123.***.***-01).

    @JsonProperty("Telefone")
    private String phone;

    @JsonProperty("Email")
    @JsonSerialize(using = EmailMaskSerializer.class)
    private String email; // Sai mascarado no JSON (ex.: di***@gmail.com).

    @JsonProperty("Endereço")
    private String address;

    @JsonProperty("Género")
    private String gender;

    /**
     * URL do avatar da pessoa.
     *
     * É um campo opcional: se o valor for null, não será enviado no JSON,
     * devido à configuração JsonInclude.Include.NON_NULL da classe.
     */
    @JsonProperty("Avatar")
    private String avatar;

    /**
     * Indicador interno usado pelo assembler HATEOAS para decidir se deve
     * adicionar o link do avatar.
     *
     * Não faz parte do contrato serializado da API. O @JsonIgnore no campo
     * já exclui a propriedade inteira (campo, getter e setter) do JSON.
     */
    @JsonIgnore
    private boolean avatarAvailable;

    /**
     * Perfil (papel) da pessoa no sistema.
     *
     * Ainda não faz parte do JSON: não existe no banco nem na entidade
     * (veja o comentário de contrato acima da classe).
     */
    @JsonIgnore
    private PersonRole role;

    // ========================================================================
    // RELACIONAMENTOS (de propósito, não existem aqui)
    // ========================================================================
    //
    // Este DTO NÃO possui lista de livros, pedidos ou produtos.
    // Os papéis de negócio (autor, cliente, vendedor) nascem dos relacionamentos
    // e aparecem no DTO de quem tem a regra:
    //
    //   BookDTO.author     -> resumo da pessoa (id e nome)
    //   OrderDTO.customer  -> resumo da pessoa (id e nome)
    //
    // Para listar os livros de um autor, use um endpoint próprio
    // (ex.: GET /books?authorId={id}) consultando o BookRepository.
    //
    // ========================================================================

    // ========================================================================
    // CONSTRUTORES
    // ========================================================================

    // Construtor padrão (exigido pelo Jackson e por frameworks de mapeamento)
    public PersonDTOV2() {
    }

    // Construtor parametrizado
    public PersonDTOV2(
            Long id,
            String firstName,
            String lastName,
            LocalDate birthDate,
            String cpf,
            String phone,
            String email,
            String address,
            String gender,
            PersonRole role
    ) {
        this.id = id;
        this.firstName = firstName;
        this.lastName = lastName;
        this.birthDate = birthDate;
        this.cpf = cpf;
        this.phone = phone;
        this.email = email;
        this.address = address;
        this.gender = gender;
        this.role = role;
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

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public LocalDate getBirthDate() {
        return birthDate;
    }

    public void setBirthDate(LocalDate birthDate) {
        this.birthDate = birthDate;
    }

    public String getCpf() {
        return cpf;
    }

    public void setCpf(String cpf) {
        this.cpf = cpf;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getGender() {
        return gender;
    }

    public void setGender(String gender) {
        this.gender = gender;
    }

    public String getAvatar() {
        return avatar;
    }

    public void setAvatar(String avatar) {
        this.avatar = avatar;
    }

    public boolean isAvatarAvailable() {
        return avatarAvailable;
    }

    public void setAvatarAvailable(boolean avatarAvailable) {
        this.avatarAvailable = avatarAvailable;
    }

    public PersonRole getRole() {
        return role;
    }

    public void setRole(PersonRole role) {
        this.role = role;
    }

    // ========================================================================
    // EQUALS AND HASHCODE (Baseados no ID único)
    // ========================================================================
    //
    // Dois DTOs são iguais quando representam a mesma pessoa (mesmo ID).
    // Um DTO ainda sem ID (null) só é igual a si mesmo: sem essa regra, dois
    // cadastros novos e diferentes seriam considerados "o mesmo" num Set.
    //
    // Os links HATEOAS (herdados de RepresentationModel) ficam de fora de
    // propósito: eles descrevem a apresentação, não a identidade da pessoa.
    //
    // ========================================================================

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof PersonDTOV2 personDTO)) {
            return false;
        }
        return id != null && Objects.equals(id, personDTO.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    // ========================================================================
    // SERIALIZADOR CUSTOMIZADO: MASCARAMENTO DE CPF
    // ========================================================================
    //
    // Aceita CPF com ou sem pontuação (só os dígitos são considerados).
    // Se o valor não tiver exatamente 11 dígitos, é mascarado por completo:
    // um dado inválido nunca deve vazar sem máscara.
    //
    // Valor null: ao serializar um DTO inteiro, o Jackson já trata null por
    // conta própria (e o NON_NULL omite o campo). Mesmo assim o serializador
    // pode ser chamado diretamente (ex.: em testes unitários), então o null é
    // tratado aqui também: escreve null em vez de lançar NullPointerException.
    //
    // ========================================================================

    public static class CpfMaskSerializer extends JsonSerializer<String> {

        private static final String MASCARA_TOTAL = "***.***.***-**";

        @Override
        public void serialize(
                String value,
                JsonGenerator gen,
                SerializerProvider serializers
        ) throws IOException {

            if (value == null) {
                gen.writeNull();
                return;
            }

            String digitos = value.replaceAll("\\D", "");

            if (digitos.length() != 11) {
                gen.writeString(MASCARA_TOTAL);
                return;
            }

            // Mantém os 3 primeiros e os 2 últimos dígitos (ex.: 123.***.***-01).
            gen.writeString(digitos.substring(0, 3) + ".***.***-" + digitos.substring(9));
        }
    }

    // ========================================================================
    // SERIALIZADOR CUSTOMIZADO: MASCARAMENTO DE E-MAIL
    // ========================================================================
    //
    // Mantém o início do nome (1 caractere se o nome tiver até 2, senão 2) e
    // o domínio completo. Usa o ÚLTIMO "@" como separador e, se o valor for
    // inválido (sem "@" ou sem nome antes dele), mascara tudo.
    //
    // ========================================================================

    public static class EmailMaskSerializer extends JsonSerializer<String> {

        private static final String MASCARA_TOTAL = "***";

        @Override
        public void serialize(
                String value,
                JsonGenerator gen,
                SerializerProvider serializers
        ) throws IOException {

            // Mesmo tratamento de null do CPF (veja o comentário acima).
            if (value == null) {
                gen.writeNull();
                return;
            }

            int posicaoArroba = value.lastIndexOf('@');

            if (posicaoArroba <= 0) {
                gen.writeString(MASCARA_TOTAL);
                return;
            }

            String nome = value.substring(0, posicaoArroba);
            String dominio = value.substring(posicaoArroba); // inclui o "@"

            int visiveis = nome.length() <= 2 ? 1 : 2;

            gen.writeString(nome.substring(0, visiveis) + "***" + dominio);
        }
    }

    // ========================================================================
    // TO STRING
    // ========================================================================
    //
    // Dados sensíveis como CPF e e-mail são omitidos do toString()
    // para evitar exposição em logs ou mensagens de debug.
    //
    // ========================================================================

    @Override
    public String toString() {
        return "PersonDTOV2{" +
                "id=" + id +
                ", firstName='" + firstName + '\'' +
                ", lastName='" + lastName + '\'' +
                ", birthDate=" + birthDate +
                ", phone='" + phone + '\'' +
                ", role=" + role +
                '}';
    }
}