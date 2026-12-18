/*
 * ==============================================================================
 * Migration: V17__Alter_Table_Users_Email_Cpf.sql
 * Descrição: O e-mail passa a ser o login do usuário (user_name vira email) e
 *            a tabela users ganha a coluna cpf, ambos com unicidade.
 * ==============================================================================
 */

/*
 * Passo 1: user_name passa a se chamar email.
 * O RENAME mantém os dados e a constraint de unicidade; só muda os nomes.
 * Renomear a constraint também renomeia o índice que o Postgres criou para ela.
 */
ALTER TABLE public.users RENAME COLUMN user_name TO email;
ALTER TABLE public.users RENAME CONSTRAINT uk_user_name TO uk_user_email;

/*
 * Passo 2: Nova coluna cpf (somente os 11 dígitos, sem pontos e traço).
 * Fica NULL-able para não quebrar linhas que já existam em users.
 * No PostgreSQL, vários NULL não violam um UNIQUE, então a regra só vale
 * para quem tiver CPF preenchido.
 */
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS cpf VARCHAR(11);

ALTER TABLE public.users ADD CONSTRAINT uk_user_cpf UNIQUE (cpf);

/*
 * Passo 3: Garante no banco que o CPF só tenha 11 dígitos numéricos.
 * NULL passa no CHECK, então não conflita com o passo 2.
 */
ALTER TABLE public.users
    ADD CONSTRAINT ck_user_cpf_formato CHECK (cpf ~ '^[0-9]{11}$');