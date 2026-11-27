/*
 * ==============================================================================
 * Migration: V10__Add_Avatar_To_Person.sql
 * Descrição: Adiciona a coluna avatar à tabela person para armazenar o nome
 *            do arquivo de imagem da pessoa.
 *
 * Observações:
 * - Guarda apenas o nome do arquivo salvo em disco (UUID + extensão),
 *   por exemplo: 1ccdc936-9690-4575-ad09-b6a7fec6e3e3.jpg.
 *   Esse nome é devolvido pelo FileStorageService. A URL de download é
 *   montada na resposta da API.
 * - A coluna permite valores NULL, pois as pessoas já cadastradas ainda
 *   não têm avatar.
 * ==============================================================================
 */

/* Adiciona a coluna avatar à tabela person. */
ALTER TABLE public.person
    ADD COLUMN avatar VARCHAR(255);

/*
 * Verificar as migrações aplicadas:
 * SELECT installed_rank, version, description, script, checksum, success
 * FROM flyway_schema_history
 * ORDER BY installed_rank;
 *
 * Ver as colunas da tabela person:
 * SELECT column_name
 * FROM information_schema.columns
 * WHERE table_name = 'person';
 *
 * Para refazer a migração, não apague manualmente o registro do Flyway.
 * Em desenvolvimento, reverta a migração usando o procedimento adequado
 * ao projeto e execute-a novamente.
 *
 *DELETE FROM flyway_schema_history WHERE version = '10';

* confirmar se a coluna avatar foi adicionada:
     SELECT column_name
    FROM information_schema.columns
    WHERE table_schema = 'public'
        AND table_name = 'person'
        AND column_name = 'avatar';

 * Para verificar os dados da tabela person, execute:
     SELECT *
    FROM public.person;
 */