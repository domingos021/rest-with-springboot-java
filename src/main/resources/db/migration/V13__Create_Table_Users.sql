/*
 * ==============================================================================
 * Migration: V13__Create_Table_Users.sql
 * Descrição: Cria a tabela users, que armazena os usuários que se autenticam
 *            no sistema, com os status de conta usados pelo Spring Security.
 * ==============================================================================
 */

/*
 * Passo 1: Criação da tabela users de forma segura (apenas se não existir)
 */
CREATE TABLE IF NOT EXISTS public.users (
    id BIGSERIAL PRIMARY KEY,
    user_name VARCHAR(255),
    full_name VARCHAR(255),
    password VARCHAR(255),
    account_non_expired BOOLEAN,
    account_non_locked BOOLEAN,
    credentials_non_expired BOOLEAN,
    enabled BOOLEAN,
    CONSTRAINT uk_user_name UNIQUE (user_name)
    );