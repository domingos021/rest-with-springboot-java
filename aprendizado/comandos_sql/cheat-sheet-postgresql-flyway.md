# 🛠️ Cheat Sheet: PostgreSQL e Flyway no dia a dia

Guia de consulta para usar no pgAdmin ou em outra ferramenta SQL. Os exemplos cobrem o histórico do Flyway, consultas, alterações de dados, estrutura das tabelas, transações, CRUD, relações e reinicialização do schema.

> **Contexto importante:** os comandos de dados e de reset devem ser usados somente no banco de desenvolvimento/estudo. Antes de executar UPDATE, DELETE, DROP ou qualquer alteração destrutiva, confirme o banco selecionado e faça backup se os dados forem importantes.

---

## 1. 📜 Histórico de migrations do Flyway

O Flyway registra as migrations executadas na tabela flyway_schema_history. Esse histórico permite saber quais scripts foram aplicados, em que ordem e se terminaram com sucesso.

### Histórico completo, ordenado pela aplicação

~~~sql
SELECT *
FROM public.flyway_schema_history
ORDER BY installed_rank;
~~~

Use esta consulta para inspecionar a sequência em que o Flyway aplicou as migrations.

### Visualização simples

~~~sql
SELECT *
FROM public.flyway_schema_history;
~~~

Esta consulta mostra o histórico sem ordenar explicitamente os resultados. Para uma sequência previsível, prefira a consulta anterior com ORDER BY.

### Colunas úteis do histórico

~~~sql
SELECT
    installed_rank,
    version,
    description,
    script,
    checksum,
    success
FROM public.flyway_schema_history
ORDER BY installed_rank;
~~~

- version: número da migration, como 10;
- description: descrição incluída no nome do arquivo;
- script: nome do arquivo executado;
- checksum: valor usado para detectar alterações no script depois de aplicado;
- success: informa se a execução terminou com sucesso.

### Regra importante para migrations versionadas

Depois que uma migration versionada foi aplicada, não edite o arquivo. Para uma mudança nova, crie outra migration com uma versão seguinte, como V11__Ajustar_Coluna_Avatar.sql. Assim, qualquer ambiente consegue aplicar as mudanças na mesma ordem.

Se o Flyway indicar checksum mismatch, compare o script local com o que foi aplicado. Restaure o arquivo original quando possível. Use flyway repair somente depois de confirmar que o schema do banco já corresponde ao SQL atual; repair ajusta o histórico, mas não executa alterações no schema.

---

## 2. 🔍 Consultas e manipulação de dados (DML)

DML significa Data Manipulation Language: comandos que consultam, inserem, atualizam ou removem linhas.

### Consultar dados

~~~sql
-- person corresponde à tabela no banco de dados.
SELECT *
FROM public.person;
~~~

Consulta todas as linhas e colunas. A tabela person inclui dados pessoais e pode conter senha codificada; evite compartilhar resultados completos ou capturas de tela sem ocultar dados sensíveis.

~~~sql
SELECT *
FROM public.person
WHERE id = 1;
~~~

Consulta somente o registro cujo id é 1.

Para consultar apenas os campos necessários, prefira listar as colunas:

~~~sql
SELECT id, first_name, last_name, email, role
FROM public.person
WHERE id = 1;
~~~

### Inserir um registro

Este exemplo simples foi mantido como referência:

~~~sql
-- A inserção mínima só funciona se as colunas omitidas aceitarem NULL
-- ou tiverem valores padrão no schema atual.
INSERT INTO public.person (first_name, last_name, address, gender)
VALUES ('João', 'Silva', 'Brasília - DF', 'Male');
~~~

Na entidade Person do projeto, campos como cpf, email, password e role também podem ser obrigatórios. Consulte a estrutura real antes de executar. Um exemplo mais completo para um schema com esses campos é:

~~~sql
INSERT INTO public.person (
    first_name,
    last_name,
    cpf,
    email,
    password,
    address,
    gender,
    role
)
VALUES (
    'João',
    'Silva',
    '000.000.000-00',
    'joao.silva@example.com',
    '$2a$10$substituaPorUmHashBCryptValido',
    'Brasília - DF',
    'Male',
    'CLIENT'
);
~~~

A senha deve ser um hash BCrypt válido se o registro for usado para autenticação. Não grave senha em texto puro. Use valores fictícios somente em uma base local de estudo.

### Atualizar dados

Atualize uma coluna específica de um registro. O WHERE limita a alteração ao id indicado:

~~~sql
-- Atualiza somente first_name para o registro de id = 1.
UPDATE public.person
SET first_name = 'Carlos'
WHERE id = 1;
~~~

Atualize mais de uma coluna do mesmo registro:

~~~sql
-- Atualiza várias informações da pessoa de id = 1.
UPDATE public.person
SET first_name = 'Carlos',
    last_name = 'Oliveira',
    address = 'Taguatinga - DF'
WHERE id = 1;
~~~

A cláusula WHERE é essencial. Sem ela, o PostgreSQL atualiza todas as linhas da tabela.

Antes de um UPDATE importante, confirme os registros que serão afetados:

~~~sql
SELECT id, first_name, last_name
FROM public.person
WHERE id = 1;
~~~

### Deletar dados

~~~sql
-- Remove somente a pessoa de id = 1.
DELETE FROM public.person
WHERE id = 1;
~~~

Uma chave estrangeira pode impedir a exclusão quando outras tabelas dependem do registro. Sem WHERE, o comando remove todas as linhas da tabela.

---

## 3. 📋 Estrutura e inspeção (DDL e metadados)

DDL significa Data Definition Language: comandos que criam ou alteram tabelas, colunas, índices e outras estruturas.

### Listar tabelas do schema public

~~~sql
SELECT table_name
FROM information_schema.tables
WHERE table_schema = 'public'
  AND table_type = 'BASE TABLE'
ORDER BY table_name;
~~~

### Ver as colunas de person

~~~sql
SELECT
    column_name,
    data_type,
    is_nullable,
    character_maximum_length
FROM information_schema.columns
WHERE table_schema = 'public'
  AND table_name = 'person'
ORDER BY ordinal_position;
~~~

A consulta mostra nome, tipo, possibilidade de NULL e tamanho máximo de colunas textuais.

### Conferir especificamente a coluna avatar

~~~sql
SELECT
    column_name,
    data_type,
    is_nullable,
    character_maximum_length
FROM information_schema.columns
WHERE table_schema = 'public'
  AND table_name = 'person'
  AND column_name = 'avatar';
~~~

A coluna avatar deve permitir NULL e ter tamanho suficiente para guardar a chave gerada, por exemplo UUID + extensão.

### Criação de tabela: exemplo de referência

O exemplo abaixo foi mantido. Ele serve para estudar DDL ou criar uma tabela isolada. Na aplicação, porém, o Flyway é responsável pelo schema: não crie manualmente public.person, pois isso pode divergir das migrations e do mapeamento JPA.

~~~sql
CREATE TABLE IF NOT EXISTS public.person (
    id SERIAL PRIMARY KEY,
    first_name VARCHAR(80) NOT NULL,
    last_name VARCHAR(80) NOT NULL,
    address VARCHAR(100) NOT NULL,
    gender VARCHAR(6) NOT NULL,
    email VARCHAR(100),
    cpf VARCHAR(14),
    password VARCHAR(255),
    role VARCHAR(20)
);
~~~

O schema real do projeto pode ter tipos, tamanhos e restrições diferentes. A fonte de verdade é a sequência de migrations aplicada pelo Flyway, junto ao mapeamento da entidade.

---

## 4. 🔒 Controle de transações

Uma transação agrupa comandos para que sejam confirmados ou desfeitos em conjunto.

### Exemplo seguro para testar uma alteração

~~~sql
BEGIN;

UPDATE public.person
SET first_name = 'Carlos'
WHERE id = 1;

-- Confira o resultado antes de confirmar.
SELECT id, first_name
FROM public.person
WHERE id = 1;

COMMIT;
~~~

COMMIT confirma as alterações. Use ROLLBACK no lugar de COMMIT se decidir desfazer:

~~~sql
ROLLBACK;
~~~

COMMIT e ROLLBACK são alternativas: depois de executar um deles, a transação termina. Não execute os dois esperando que o ROLLBACK desfaça um COMMIT já concluído.

---

## 5. 🔄 CRUD completo na tabela person

CRUD representa Create, Read, Update e Delete: criar, consultar, atualizar e remover dados.

### 5.1 🏗️ CREATE — inserir uma pessoa

~~~sql
-- Insere um registro na tabela person.
INSERT INTO public.person (
    first_name,
    last_name,
    address,
    gender,
    email,
    cpf,
    password,
    role
)
VALUES (
    'Diniz',
    'Jovete',
    'Brasília - DF',
    'Male',
    'diniz@example.com',
    '000.000.000-00',
    '$2a$10$substituaPorUmHashBCryptValido',
    'CLIENT'
);
~~~

O exemplo original usava role ADMIN e um hash BCrypt ilustrativo. Para evitar criar uma conta privilegiada por acidente, o exemplo está como CLIENT. Só use ADMIN em uma base local e quando isso fizer parte do teste. O texto de hash de exemplo precisa ser substituído por um hash válido.

### 5.2 🔍 READ — consultar pessoas

~~~sql
-- Buscar todos os registros.
SELECT *
FROM public.person;
~~~

~~~sql
-- Buscar uma pessoa por ID.
SELECT *
FROM public.person
WHERE id = 1;
~~~

~~~sql
-- Buscar por nome e retornar apenas alguns campos.
SELECT id, first_name, email, role
FROM public.person
WHERE first_name ILIKE '%Diniz%';
~~~

ILIKE faz uma busca sem diferenciar letras maiúsculas e minúsculas. Os sinais % permitem encontrar o texto em qualquer posição do nome.

### 5.3 ✏️ UPDATE — atualizar uma pessoa

~~~sql
-- Atualiza nome, e-mail e papel da pessoa de id = 8.
UPDATE public.person
SET first_name = 'Filipe',
    email = 'filipe@yahoo.com',
    role = 'CLIENT'
WHERE id = 8;
~~~

~~~sql
-- Atualiza somente o gênero da pessoa de id = 3.
UPDATE public.person
SET gender = 'Male'
WHERE id = 3;
~~~

Confirme o id com um SELECT antes de atualizar. Restrições únicas, como email e cpf, podem rejeitar valores já usados por outra pessoa.

### 5.4 🗑️ DELETE — remover uma pessoa

~~~sql
-- Deleta somente a pessoa de id = 1.
DELETE FROM public.person
WHERE id = 1;
~~~

Relacionamentos com livros ou pedidos podem bloquear a exclusão. No projeto, as regras de negócio do PersonService também podem impedir a remoção mesmo quando o SQL, isoladamente, seria válido.

---

## 6. ♻️ Resetar o schema public do zero

> **Atenção: operação destrutiva.** DROP SCHEMA public CASCADE remove tabelas, dados, constraints, sequences, views e também public.flyway_schema_history. Use somente em um banco local descartável ou depois de backup.

Pare a aplicação para evitar conexões ou gravações enquanto o schema é removido.

~~~sql
DROP SCHEMA public CASCADE;
~~~

Esse comando remove o schema public e os objetos contidos nele. CASCADE também remove objetos que dependam desses objetos.

Recrie o schema:

~~~sql
CREATE SCHEMA public;
~~~

Depois, inicie a aplicação. O Flyway aplicará novamente as migrations disponíveis, e os seeds ativos poderão carregar os dados de desenvolvimento. Se a aplicação estiver conectada ao próprio banco, o reset do schema não exige apagar e recriar o database inteiro.

Para confirmar o schema ativo antes do reset:

~~~sql
SELECT current_database(), current_schema();
~~~

Não apague manualmente linhas isoladas da flyway_schema_history para contornar um checksum mismatch. Restaure a migration original ou use o procedimento de Flyway apropriado depois de confirmar que o schema corresponde aos scripts.

---

## 7. 🔗 Testar relações entre livros e pessoas

Este exemplo relaciona livros aos seus autores usando author_id:

~~~sql
SELECT
    b.title,
    p.first_name,
    p.last_name
FROM public.books AS b
JOIN public.person AS p
    ON b.author_id = p.id;
~~~

JOIN retorna somente livros que têm uma pessoa correspondente em author_id.

Para incluir todos os livros, mesmo que não haja autor correspondente, use LEFT JOIN:

~~~sql
SELECT
    b.title,
    p.first_name,
    p.last_name
FROM public.books AS b
LEFT JOIN public.person AS p
    ON b.author_id = p.id;
~~~

O nome real da tabela de livros pode ser book, books ou outro, conforme as migrations do projeto. Consulte information_schema antes de executar se não tiver certeza.

---

## 8. ✅ Hábitos seguros no pgAdmin

1. Antes de executar qualquer comando, confira o nome do banco e do schema:
   ~~~sql
   SELECT current_database(), current_schema();
   ~~~

2. Para UPDATE ou DELETE, execute primeiro um SELECT com o mesmo WHERE.

3. Use transações para alterações manuais que possam ser desfeitas; confirme com COMMIT somente depois de revisar o resultado.

4. Em INSERTs, forneça as colunas explicitamente. Isso deixa o comando mais claro e evita depender da ordem física das colunas.

5. Não use CREATE TABLE manualmente em uma aplicação administrada pelo Flyway. Crie uma migration versionada.

6. Não edite migrations versionadas que já foram aplicadas. Crie uma nova versão para alterações posteriores.

7. Evite SELECT * quando a tabela contém dados sensíveis, especialmente cpf e password.

8. Reserve DROP SCHEMA public CASCADE para um banco local descartável e confirme que está conectado ao banco correto.



---

## 9. ⚡ Comandos frequentes para consultas do dia a dia

### Ordenar resultados e limitar a quantidade

~~~sql
-- Mostra as 10 pessoas mais recentes, conforme o ID.
SELECT id, first_name, last_name, email
FROM public.person
ORDER BY id DESC
LIMIT 10;
~~~

ORDER BY define a ordenação; DESC significa decrescente e ASC, crescente. LIMIT restringe quantas linhas são retornadas.

Para navegar por blocos de resultados:

~~~sql
-- Pula as primeiras 20 linhas e retorna as 10 seguintes.
SELECT id, first_name, last_name, email
FROM public.person
ORDER BY id
LIMIT 10
OFFSET 20;
~~~

Use uma ordenação estável, como id, ao paginar. Sem ORDER BY, a ordem não é garantida.

### Contar registros

~~~sql
-- Conta todas as pessoas.
SELECT COUNT(*) AS total_people
FROM public.person;
~~~

~~~sql
-- Conta quantas pessoas existem por papel.
SELECT role, COUNT(*) AS total
FROM public.person
GROUP BY role
ORDER BY role;
~~~

COUNT(*) conta linhas. GROUP BY agrupa os resultados por valor de role.

### Inserir e retornar o registro criado

~~~sql
-- Insere e retorna o ID e o e-mail gerados para o novo registro.
INSERT INTO public.person (
    first_name,
    last_name,
    cpf,
    email,
    password,
    address,
    gender,
    role
)
VALUES (
    'Ana',
    'Souza',
    '111.222.333-44',
    'ana.souza@example.com',
    '$2a$10$substituaPorUmHashBCryptValido',
    'Brasília - DF',
    'Female',
    'CLIENT'
)
RETURNING id, first_name, email;
~~~

RETURNING devolve colunas da linha inserida sem exigir um SELECT separado.

### Atualizar e confirmar o que mudou

~~~sql
UPDATE public.person
SET address = 'Brasília - DF'
WHERE id = 1
RETURNING id, first_name, address;
~~~

RETURNING mostra as linhas afetadas pelo UPDATE. Se nenhuma linha aparecer, o WHERE não encontrou registros.

### Evitar inserção duplicada quando apropriado

~~~sql
INSERT INTO public.person (
    first_name,
    last_name,
    cpf,
    email,
    password,
    address,
    gender,
    role
)
VALUES (
    'Ana',
    'Souza',
    '111.222.333-44',
    'ana.souza@example.com',
    '$2a$10$substituaPorUmHashBCryptValido',
    'Brasília - DF',
    'Female',
    'CLIENT'
)
ON CONFLICT (email) DO NOTHING;
~~~

ON CONFLICT atua sobre uma restrição única existente. DO NOTHING ignora o INSERT quando o email já existe. Use com cuidado: no fluxo normal da aplicação, as regras de negócio e a resposta de conflito pertencem ao service, e um conflito por CPF também pode continuar ocorrendo.

### Conferir a versão e o banco conectado

~~~sql
SELECT version();
~~~

Mostra a versão do PostgreSQL ao qual a sessão está conectada.

~~~sql
SELECT current_database(), current_schema();
~~~

Confirma o banco e o schema da conexão atual. É especialmente útil antes de operações de reset ou manutenção.

### Examinar uma consulta mais lenta

~~~sql
EXPLAIN
SELECT id, first_name, email
FROM public.person
WHERE email = 'ana.souza@example.com';
~~~

EXPLAIN mostra o plano estimado de execução sem executar a consulta. Para medir execução real, PostgreSQL também oferece EXPLAIN ANALYZE; use-o com cautela porque ele executa a consulta.

