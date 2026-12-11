/*
 * ==============================================================================
 * Migration: V11__Create_Table_Permission.sql
 * Descrição: Cria a tabela permission, que armazena as permissões (perfis)
 *            atribuídas aos usuários (ex.: ADMIN, MANAGER, COMMON_USER).
 * ==============================================================================
 */

/*
 * Passo 1: Criação da tabela permission de forma segura (apenas se não existir)
 */
CREATE TABLE IF NOT EXISTS public.permission (
         id BIGSERIAL PRIMARY KEY,
         description VARCHAR(255) DEFAULT NULL
    );