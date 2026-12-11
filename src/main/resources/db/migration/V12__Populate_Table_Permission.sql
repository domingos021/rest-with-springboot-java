/*
 * ==============================================================================
 * Migration: V12__Populate_Table_Permission.sql
 * Descrição: Insere as permissões padrão do sistema na tabela permission.
 * ==============================================================================
 */

/*
 * Passo 1: Inserção das permissões iniciais
 */
INSERT INTO public.permission (description)
VALUES ('ADMIN'),
       ('MANAGER'),
       ('COMMON_USER');