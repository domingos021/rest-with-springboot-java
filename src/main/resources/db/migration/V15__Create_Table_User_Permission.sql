/*
 * ==============================================================================
 * Migration: V15__Create_Table_User_Permission.sql
 * Descrição: Cria a tabela de associação entre usuários e permissões.
 * ==============================================================================
 */

/*
 * Passo 1: Criação da tabela user_permission
 */
CREATE TABLE IF NOT EXISTS public.user_permission (
    id_user BIGINT NOT NULL,
    id_permission BIGINT NOT NULL,
    PRIMARY KEY (id_user, id_permission),
    CONSTRAINT fk_user_permission
    FOREIGN KEY (id_user) REFERENCES public.users (id),
    CONSTRAINT fk_user_permission_permission
    FOREIGN KEY (id_permission) REFERENCES public.permission (id)
    );

/*
 * Passo 2: Criação do índice para id_permission
 */
CREATE INDEX IF NOT EXISTS idx_user_permission_id_permission
    ON public.user_permission (id_permission);