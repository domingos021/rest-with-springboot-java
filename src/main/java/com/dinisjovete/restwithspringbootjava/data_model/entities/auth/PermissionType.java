package com.dinisjovete.restwithspringbootjava.data_model.entities.auth;

/**
 * ============================================================================
 * ENUM: PermissionType
 * ============================================================================
 *
 * Lista, em um único lugar do código, os nomes das permissões que existem
 * na tabela public.permission (coluna description).
 *
 * Serve para evitar texto solto como "ADMIN" espalhado pelo projeto: um erro
 * de digitação passa a ser erro de compilação, e não falha em tempo de execução.
 *
 * O banco continua sendo a fonte das permissões. Ao criar uma permissão nova,
 * ela entra em dois lugares: em uma migration e aqui.
 *
 * Os nomes das constantes devem ser IGUAIS ao valor gravado em description,
 * porque usamos name() para buscar a permissão no banco.
 */
public enum PermissionType {
    ADMIN,
    MANAGER,
    COMMON_USER
}