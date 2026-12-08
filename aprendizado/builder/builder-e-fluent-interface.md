# Padrão Builder e Fluent Interface

## Guia prático com exemplos em Java

## 1. Visão geral

O **Builder** é um padrão criacional que ajuda a construir objetos quando há muitos parâmetros, opções ou regras de validação. Em vez de concentrar tudo em um construtor longo, a criação acontece por etapas nomeadas.

**Fluent Interface** (interface fluente) é um estilo de API no qual cada operação retorna um objeto que permite continuar a expressão, normalmente por encadeamento de chamadas.

Os conceitos são relacionados, mas não são sinônimos:

- **Builder** responde: *como organizar a construção de um objeto complexo?*
- **Fluent Interface** responde: *como tornar uma API natural de ler e encadear?*
- Um Builder pode oferecer uma Fluent Interface, mas uma Fluent Interface não precisa ser um Builder.

Exemplo de encadeamento:

```java
Pedido pedido = Pedido.builder()
    .cliente("Ana")
    .adicionarItem("Livro", 2)
    .frete(12.50)
    .build();
```

A leitura se aproxima de uma sequência de instruções: criar um pedido, informar o cliente, adicionar itens, definir o frete e concluir.

---

## 2. O problema: construtores difíceis de entender

Considere um relatório que aceita título, autor, formato, inclusão de sumário, número de cópias e senha. Um construtor posicional pode ficar assim:

```java
Relatorio relatorio = new Relatorio(
    "Vendas do trimestre",
    "Ana",
    "PDF",
    true,
    3,
    null
);
```

Mesmo que a assinatura seja conhecida, a chamada não deixa claro o que `true`, `3` e `null` significam. A situação piora à medida que aparecem novos parâmetros opcionais ou combinações inválidas.

Uma alternativa comum é criar vários construtores sobrecarregados, mas isso pode gerar muitas combinações e tornar a classe difícil de manter. O Builder organiza as opções com nomes e concentra a validação no momento apropriado.

---

## 3. O padrão Builder

### 3.1 Intenção

Separar o processo de construção da representação final do objeto. O chamador configura as opções gradualmente; ao final, o Builder cria o objeto pronto.

### 3.2 Estrutura típica

Um Builder convencional costuma ter:

1. **Produto**: o objeto final, como `Relatorio`.
2. **Builder**: objeto auxiliar que guarda as opções durante a configuração.
3. **Métodos de configuração**: operações como `titulo(...)` ou `comSumario(...)`.
4. **Método de finalização**: geralmente chamado `build()`, que valida e produz o produto.

O Builder pode ser uma classe separada ou uma classe interna do produto. Em Java, a classe interna estática é uma forma comum porque mantém a lógica de construção próxima do tipo criado.

### 3.3 Exemplo completo

```java
import java.util.Objects;

public final class Relatorio {
    private final String titulo;
    private final String autor;
    private final Formato formato;
    private final boolean incluirSumario;
    private final int copias;
    private final String senha;

    private Relatorio(Builder builder) {
        this.titulo = builder.titulo;
        this.autor = builder.autor;
        this.formato = builder.formato;
        this.incluirSumario = builder.incluirSumario;
        this.copias = builder.copias;
        this.senha = builder.senha;
    }

    public static Builder builder(String titulo) {
        return new Builder(titulo);
    }

    public String getTitulo() { return titulo; }
    public String getAutor() { return autor; }
    public Formato getFormato() { return formato; }
    public boolean isIncluirSumario() { return incluirSumario; }
    public int getCopias() { return copias; }
    public String getSenha() { return senha; }

    public enum Formato {
        PDF, HTML, CSV
    }

    public static final class Builder {
        private final String titulo;
        private String autor = "Não informado";
        private Formato formato = Formato.PDF;
        private boolean incluirSumario = false;
        private int copias = 1;
        private String senha;

        private Builder(String titulo) {
            this.titulo = Objects.requireNonNull(titulo, "titulo é obrigatório").trim();
            if (this.titulo.isEmpty()) {
                throw new IllegalArgumentException("titulo não pode ser vazio");
            }
        }

        public Builder autor(String autor) {
            this.autor = Objects.requireNonNull(autor, "autor não pode ser nulo").trim();
            if (this.autor.isEmpty()) {
                throw new IllegalArgumentException("autor não pode ser vazio");
            }
            return this;
        }

        public Builder formato(Formato formato) {
            this.formato = Objects.requireNonNull(formato, "formato é obrigatório");
            return this;
        }

        public Builder incluirSumario() {
            this.incluirSumario = true;
            return this;
        }

        public Builder copias(int copias) {
            if (copias < 1 || copias > 20) {
                throw new IllegalArgumentException("copias deve estar entre 1 e 20");
            }
            this.copias = copias;
            return this;
        }

        public Builder protegidoPor(String senha) {
            this.senha = Objects.requireNonNull(senha, "senha não pode ser nula");
            if (this.senha.length() < 8) {
                throw new IllegalArgumentException("senha deve ter pelo menos 8 caracteres");
            }
            return this;
        }

        public Relatorio build() {
            if (formato == Formato.CSV && incluirSumario) {
                throw new IllegalStateException("CSV não permite sumário neste relatório");
            }
            return new Relatorio(this);
        }
    }
}
```

Uso:

```java
Relatorio relatorio = Relatorio.builder("Vendas do trimestre")
    .autor("Ana Souza")
    .formato(Relatorio.Formato.PDF)
    .incluirSumario()
    .copias(3)
    .protegidoPor("senha-segura")
    .build();
```

A configuração obrigatória (`titulo`) é solicitada logo na criação do Builder. As opções restantes têm valores padrão ou são definidas explicitamente. O `build()` valida regras que dependem da combinação de opções e retorna um `Relatorio` imutável.

### 3.4 Por que o produto é imutável?

No exemplo, os campos do produto são `final`, e a construção finaliza todos eles de uma só vez. Depois de criado, o relatório não muda por acidente. Isso torna o estado mais previsível, especialmente quando o objeto é compartilhado entre partes do sistema ou usado em concorrência.

Imutabilidade não é exigência do padrão Builder, mas combina bem com ele: o Builder pode ser mutável durante a configuração, enquanto o produto é estável após `build()`.

---

## 4. Fluent Interface (interface fluente)

### 4.1 O que significa

Uma API fluente permite escrever uma série de operações em uma expressão contínua. Para isso, métodos de configuração normalmente retornam o próprio objeto (`this`) ou outro objeto que representa a próxima etapa.

Exemplo simples, sem construir um objeto:

```java
texto
    .trim()
    .toLowerCase()
    .replace(" ", "-");
```

A cadeia de chamadas forma uma transformação. Já no Builder, a cadeia configura o estado intermediário que será usado para criar um objeto final.

### 4.2 Características de uma boa API fluente

- Métodos com nomes claros e consistentes.
- Retorno que permita a próxima operação esperada.
- Encadeamento que preserve uma ordem de leitura natural.
- Poucos efeitos colaterais surpreendentes.
- Erros identificados em um ponto previsível.

Fluência não é apenas retornar `this`. Se os nomes forem vagos, as chamadas tiverem efeitos inesperados ou a ordem exigida não ficar clara, o encadeamento pode dificultar a leitura em vez de melhorá-la.

### 4.3 Builder fluente versus API fluente

O Builder anterior é fluente porque métodos como `autor(...)` retornam `Builder`. Mas o retorno encadeável também pode aparecer em outros contextos:

```java
public class Consulta {
    private String tabela;
    private String condicao;

    public Consulta de(String tabela) {
        this.tabela = tabela;
        return this;
    }

    public Consulta onde(String condicao) {
        this.condicao = condicao;
        return this;
    }

    public String gerarSql() {
        return "SELECT * FROM " + tabela + " WHERE " + condicao;
    }
}
```

Uso:

```java
String sql = new Consulta()
    .de("clientes")
    .onde("ativo = true")
    .gerarSql();
```

Isso é uma interface fluente, mas não necessariamente um Builder tradicional: o objeto `Consulta` é configurado e usado diretamente, em vez de produzir um produto separado e finalizado por `build()`.

---

## 5. Separando responsabilidades

| Aspecto | Builder | Fluent Interface |
|---|---|---|
| É um padrão de projeto? | Sim, padrão criacional | Não necessariamente; é um estilo de API |
| Problema principal | Construção de objetos com várias opções | Leitura e encadeamento de operações |
| Método final típico | `build()` | Depende da API; pode não existir |
| Estado intermediário | Normalmente existe um Builder | Pode existir ou não |
| Produto separado | Em geral, sim | Não é obrigatório |
| Podem ser combinados? | Sim; combinação bastante comum | Sim; Builder fluente é frequente |

**Regra prática:** quando o desafio é representar uma construção gradual com um resultado final, considere Builder. Quando o desafio é expressar uma sequência de operações de maneira legível, uma interface fluente pode ajudar. Use os dois juntos quando o Builder se beneficiar de chamadas encadeadas.

---

## 6. Variações do Builder

### 6.1 Campos opcionais e obrigatórios

Uma opção é receber os dados obrigatórios no método estático inicializador:

```java
Relatorio.builder("Vendas do trimestre")
```

Outra é deixá-los para o Builder e validar tudo em `build()`. A primeira abordagem reduz a chance de esquecer o essencial; a segunda pode ser conveniente se os dados forem coletados por etapas. A escolha depende do fluxo e da clareza da API.

### 6.2 Builder com etapas (step builder)

Quando a ordem importa, interfaces encadeadas podem restringir as chamadas possíveis. Por exemplo: primeiro definir a origem, depois o destino e só então concluir a rota. Essa técnica melhora a orientação durante a compilação, mas acrescenta interfaces e tipos. Vale usá-la quando a ordem representa uma regra importante, e não apenas para controlar detalhes triviais.

### 6.3 Builder reutilizável ou descartável

Em geral, trate cada Builder como temporário e use-o para criar um produto. Reutilizá-lo após `build()` pode confundir quem lê o código e levar a objetos com configurações herdadas. Se a reutilização for necessária, defina e documente claramente como os valores serão mantidos ou redefinidos.

---

## 7. Boas práticas

1. **Dê nomes que expressem intenção.** Prefira `incluirSumario()` quando a opção é booleana, ou `sumario(boolean)` se precisar ligar e desligar explicitamente.
2. **Defina bons valores padrão.** O comportamento sem uma opção deve ser seguro e previsível.
3. **Valide o mais cedo possível.** Valide cada valor no método que o recebe; deixe para `build()` as regras que dependem da combinação de campos.
4. **Mantenha o produto coerente.** Evite deixar o objeto final em um estado parcialmente configurado.
5. **Retorne o tipo correto.** Métodos do Builder retornam o Builder (ou a etapa seguinte); `build()` retorna o produto.
6. **Não transforme toda classe em Builder.** Para dois ou três parâmetros simples, um construtor claro ou um método fábrica pode ser suficiente.
7. **Evite cadeias excessivamente longas.** Se a expressão ficar difícil de acompanhar, quebre-a em linhas ou variáveis com nomes significativos.
8. **Considere cópias defensivas.** Se o Builder receber uma lista mutável, copie-a na construção para que mudanças externas não alterem o produto.
9. **Cuidado com a segurança.** Não registre dados sensíveis, como senhas, em logs ou mensagens de erro.
10. **Documente combinações relevantes.** Se certas opções forem incompatíveis, deixe a regra visível na API e valide-a ao construir.

---

## 8. Erros comuns

### 8.1 Confundir encadeamento com Builder

Retornar `this` torna possível encadear, mas não define por si só o padrão Builder. É necessário olhar para o objetivo e para a estrutura: existe uma construção gradual que produz um objeto final?

### 8.2 Adiar todas as validações para o final

Se `copias(-1)` só falhar muito depois, será mais difícil localizar o problema. Valide valores individuais assim que forem recebidos e reserve `build()` para invariantes combinadas.

### 8.3 Criar métodos genéricos demais

Métodos como `setOpcao1(...)` ou `configurar(...)` escondem intenção. Uma Fluent Interface depende de chamadas que expliquem o que está acontecendo.

### 8.4 Permitir estados inválidos no produto

Se o produto puder ser instanciado diretamente ou alterado depois, o Builder pode não garantir as regras esperadas. Controle os construtores e mutadores conforme o nível de invariância desejado.

### 8.5 Usar Builder para objetos triviais

Para `Ponto(x, y)`, por exemplo, um construtor curto pode ser mais claro do que uma sequência com dois métodos e `build()`. O padrão deve reduzir complexidade, não aumentá-la.

---

## 9. Quando usar e quando evitar

### Use Builder quando

- A criação possui muitos parâmetros, principalmente opcionais.
- Os parâmetros posicionais são difíceis de distinguir.
- Existem valores padrão úteis.
- Há validações entre diferentes opções.
- Você quer criar um objeto imutável por etapas.
- A mesma família de configurações é usada em vários lugares.

### Considere outra solução quando

- O objeto tem poucos campos e construção óbvia.
- Uma fábrica nomeada comunica melhor a intenção, como `Pedido.urgente(...)`.
- O objeto é naturalmente incremental e precisa mudar após a criação; nesse caso, um objeto de configuração ou uma API mutável explícita pode se encaixar melhor.
- A ordem das chamadas cria uma API confusa e não há ganho real no encadeamento.

---

## 10. Exemplo adicional: pedido com coleção

Este exemplo mostra um detalhe importante: proteger uma coleção mutável. O Builder mantém os itens durante a configuração; o produto recebe uma cópia imutável.

```java
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class Pedido {
    private final String cliente;
    private final List<String> itens;

    private Pedido(Builder builder) {
        this.cliente = builder.cliente;
        this.itens = List.copyOf(builder.itens);
    }

    public static Builder para(String cliente) {
        return new Builder(cliente);
    }

    public String getCliente() { return cliente; }
    public List<String> getItens() { return itens; }

    public static final class Builder {
        private final String cliente;
        private final List<String> itens = new ArrayList<>();

        private Builder(String cliente) {
            this.cliente = Objects.requireNonNull(cliente, "cliente é obrigatório");
            if (cliente.isBlank()) {
                throw new IllegalArgumentException("cliente não pode ser vazio");
            }
        }

        public Builder adicionarItem(String item) {
            Objects.requireNonNull(item, "item não pode ser nulo");
            if (item.isBlank()) {
                throw new IllegalArgumentException("item não pode ser vazio");
            }
            itens.add(item);
            return this;
        }

        public Pedido build() {
            if (itens.isEmpty()) {
                throw new IllegalStateException("pedido deve ter ao menos um item");
            }
            return new Pedido(this);
        }
    }
}
```

Uso:

```java
Pedido pedido = Pedido.para("Marina")
    .adicionarItem("Caderno")
    .adicionarItem("Caneta")
    .build();
```

`List.copyOf` cria uma visão não modificável a partir dos itens no momento da construção. Assim, a coleção usada para configurar o Builder não fica exposta no produto.

---

## 11. Como ler uma chamada Builder

Ao encontrar uma cadeia, leia-a em quatro passos:

1. **Fábrica ou entrada:** qual produto está sendo preparado?
2. **Opções:** quais valores são obrigatórios, opcionais ou assumidos por padrão?
3. **Validações:** em quais métodos elas acontecem e quais ocorrem somente ao finalizar?
4. **Conclusão:** o que `build()` devolve e quais garantias o produto oferece?

Exemplo:

```java
Relatorio.builder("Vendas do trimestre") // inicia e informa o título obrigatório
    .autor("Ana Souza")                // define o autor
    .incluirSumario()                   // ativa uma opção
    .copias(3)                          // define quantidade e valida o intervalo
    .build();                           // valida combinações e cria o relatório
```

---

## 12. Resumo

- **Builder** organiza a criação de objetos com várias opções, validações ou parâmetros.
- **Fluent Interface** é um estilo de API que permite chamadas encadeadas e legíveis.
- Um Builder frequentemente usa interface fluente, retornando `this` nos métodos de configuração.
- `build()` é o ponto natural para validar regras que dependem da configuração completa e criar o objeto final.
- A abordagem funciona especialmente bem com produtos imutáveis, valores padrão claros e validações próximas da origem.
- O encadeamento só ajuda quando os nomes e a sequência deixam a intenção mais clara.

> Em uma frase: Builder estrutura a construção; Fluent Interface estrutura a leitura das chamadas.
