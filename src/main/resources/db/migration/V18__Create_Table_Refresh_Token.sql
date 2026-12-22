/*
 * ==============================================================================
 * Migration: V18__Create_Table_Refresh_Token.sql
 * Descrição: Cria a tabela refresh_token, que armazena o hash dos refresh tokens
 *            usados para renovar o access token sem um novo login.
 * ==============================================================================
 */

/*
 * Passo 1: Criação da tabela refresh_token de forma segura (apenas se não existir)
 */
CREATE TABLE IF NOT EXISTS public.refresh_token (
                                                    id          BIGSERIAL PRIMARY KEY,
                                                    id_user     BIGINT       NOT NULL,
                                                    token_hash  VARCHAR(64)  NOT NULL,   -- SHA-256 em hexadecimal; o token original não é salvo
    family_id   UUID         NOT NULL,   -- o mesmo para todos os tokens gerados a partir de um login
    expires_at  TIMESTAMPTZ  NOT NULL,
    revoked_at  TIMESTAMPTZ  DEFAULT NULL, -- NULL = ainda não revogado
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_refresh_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_token_user FOREIGN KEY (id_user)
    REFERENCES public.users (id) ON DELETE CASCADE
    );

/*
 * Passo 2: Índices para buscar os tokens de um usuário e de uma família
 */
CREATE INDEX IF NOT EXISTS idx_refresh_token_user ON public.refresh_token (id_user);
CREATE INDEX IF NOT EXISTS idx_refresh_token_family ON public.refresh_token (family_id);