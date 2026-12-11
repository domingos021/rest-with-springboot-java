# Guia prático: PostgreSQL e Flyway

## Flyway e Hibernate
Com spring.jpa.hibernate.ddl-auto=none, o Hibernate não cria nem altera a estrutura. O Flyway executa migrations em src/main/resources/db/migration/. O histórico fica em public.flyway_schema_history.

## Consultas do histórico
No pgAdmin, conecte-se ao banco, abra o Query Tool e execute:

~~~sql
SELECT installed_rank, version, description, success, installed_on
FROM public.flyway_schema_history
ORDER BY installed_rank;
~~~

Última migration aplicada com sucesso:

~~~sql
SELECT version, description, success, installed_on
FROM public.flyway_schema_history
WHERE success = TRUE
ORDER BY installed_rank DESC
LIMIT 1;
~~~

Migrations com falha:

~~~sql
SELECT installed_rank, version, description, success, installed_on
FROM public.flyway_schema_history
WHERE success = FALSE
ORDER BY installed_rank;
~~~

## Tabelas e estrutura

~~~sql
SELECT table_name FROM information_schema.tables
WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
ORDER BY table_name;
~~~

~~~sql
SELECT column_name, data_type, is_nullable, column_default
FROM information_schema.columns
WHERE table_schema = 'public' AND table_name = 'users'
ORDER BY ordinal_position;
~~~

## Consultar os dados

Permissões:

~~~sql
SELECT id, description FROM public.permission ORDER BY id;
~~~

Usuários (sem consultar a senha):

~~~sql
SELECT id, user_name, full_name, account_non_expired,
       account_non_locked, credentials_non_expired, enabled
FROM public.users ORDER BY id;
~~~

Associações entre usuários e permissões:

~~~sql
SELECT up.id_user, u.user_name, up.id_permission, p.description
FROM public.user_permission AS up
JOIN public.users AS u ON u.id = up.id_user
JOIN public.permission AS p ON p.id = up.id_permission
ORDER BY up.id_user, up.id_permission;
~~~

Contagem dos registros:

~~~sql
SELECT 'permission' AS tabela, COUNT(*) AS quantidade FROM public.permission
UNION ALL SELECT 'users', COUNT(*) FROM public.users
UNION ALL SELECT 'user_permission', COUNT(*) FROM public.user_permission;
~~~

## Reinicializar o banco

> **Atenção:** os comandos de remoção apagam dados. Use-os somente em banco descartável ou após confirmar que os dados podem ser perdidos.

O exemplo original remove somente person e o histórico do Flyway; outras tabelas permanecem:

~~~sql
DROP TABLE IF EXISTS public.person CASCADE;
DROP TABLE IF EXISTS public.flyway_schema_history CASCADE;
~~~

Para apagar e recriar todo o schema public em banco de desenvolvimento descartável:

~~~sql
DROP SCHEMA public CASCADE;
CREATE SCHEMA public;
~~~

Depois, inicie a aplicação com Flyway habilitado para reaplicar as migrations. Apagar apenas o histórico mantendo as tabelas pode causar erros ao recriar objetos ou inserir dados já existentes.

## Checklist
1. Confirme spring.jpa.hibernate.ddl-auto=none.
2. Confira a pasta de migrations e nomes como V11__Create_Table_Permission.sql.
3. Confirme o banco e o perfil de aplicação usados.
4. No log, procure Successfully validated ... migrations e Successfully applied ... migrations.
5. Consulte public.flyway_schema_history e confirme a versão final e success = true.
