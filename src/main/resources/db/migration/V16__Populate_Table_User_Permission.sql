/*
 * ==============================================================================
 * Migration: V16__Populate_Table_User_Permission.sql
 * Descrição: Insere as associações iniciais entre usuários e permissões.
 * ==============================================================================
 */

/*
 * Passo 1: Inserção das associações iniciais
 */
INSERT INTO public.user_permission (id_user, id_permission)
VALUES
    (1, 1), -- Usuário 1 associado à permissão 1
    (2, 1), -- Usuário 2 associado à permissão 1
    (1, 2); -- Usuário 1 associado à permissão 2