package com.dinisjovete.restwithspringbootjava.csv_excel.file_importer.impl.util;

import com.dinisjovete.restwithspringbootjava.data_model.entities.enums.PersonRole;
import com.dinisjovete.restwithspringbootjava.exception.excel_csv.InvalidFileContentException;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Regras compartilhadas pelos importadores de pessoas (CSV e XLSX).
 *
 * Centraliza o que NÃO depende do formato do arquivo: nomes das colunas,
 * formato de data, validação do cabeçalho e conversão de textos.
 * Assim, uma mudança (ex.: nova coluna obrigatória) é feita num só lugar
 * e os dois importadores continuam com o mesmo comportamento.
 *
 * Pública porque fica no subpacote util e é usada pelos importadores (CsvImporter e
 * XlsxImporter), que estão no pacote impl.
 */
public final class PersonImportSupport {

    // Classe utilitária: não deve ser instanciada.
    private PersonImportSupport() {
    }

    // =====================================================================
    // NOMES DAS COLUNAS
    // =====================================================================

    /*
     * Nomes das colunas do cabeçalho, definidos num único lugar.
     * Um erro de digitação só precisa ser corrigido aqui, e a validação
     * do cabeçalho usa exatamente os mesmos nomes.
     */
    public static final String COL_ID = "ID_usuário";
    public static final String COL_FIRST_NAME = "Nome";
    public static final String COL_LAST_NAME = "Sobrenome";
    public static final String COL_BIRTH_DATE = "Data_nascimento";
    public static final String COL_CPF = "CPF";
    public static final String COL_PHONE = "Telefone";
    public static final String COL_EMAIL = "Email";
    public static final String COL_ADDRESS = "Endereço";
    public static final String COL_GENDER = "Género";
    public static final String COL_ROLE = "Perfil";
    public static final String COL_AVATAR = "Avatar";

    /*
     * Colunas que o arquivo precisa ter obrigatoriamente.
     * "Avatar" fica de fora de propósito: é opcional, e o arquivo
     * é aceito mesmo sem essa coluna.
     */
    public static final List<String> REQUIRED_HEADERS = List.of(
            COL_ID, COL_FIRST_NAME, COL_LAST_NAME, COL_BIRTH_DATE, COL_CPF,
            COL_PHONE, COL_EMAIL, COL_ADDRESS, COL_GENDER, COL_ROLE
    );

    // =====================================================================
    // FORMATO DE DATA
    // =====================================================================

    /*
     * Define o formato esperado para as datas escritas como TEXTO
     * na coluna "Data_nascimento".
     * - "uuuu" (e não "yyyy") é necessário para o modo STRICT funcionar.
     * - STRICT rejeita datas inexistentes, como 31/02/2024.
     *   No modo padrão (SMART), essa data seria corrigida em silêncio
     *   para 29/02/2024, e o erro passaria despercebido.
     */
    public static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/uuuu")
                    .withResolverStyle(ResolverStyle.STRICT);

    // =====================================================================
    // VALIDAÇÃO DO CABEÇALHO
    // =====================================================================

    /*
     * Confere se todas as colunas obrigatórias existem no cabeçalho.
     * Reúne TODAS as colunas em falta e as informa de uma vez,
     * para o usuário corrigir o arquivo numa única tentativa.
     */
    public static void validateHeaders(Collection<String> foundHeaders) {

        // Arquivo vazio: não existe nem a linha de cabeçalho.
        if (foundHeaders == null || foundHeaders.isEmpty()) {
            throw new InvalidFileContentException(
                    "Arquivo inválido: o arquivo está vazio ou não tem cabeçalho."
            );
        }

        List<String> missingHeaders = new ArrayList<>();

        for (int i = 0; i < REQUIRED_HEADERS.size(); i++) {
            String header = REQUIRED_HEADERS.get(i);

            if (!foundHeaders.contains(header)) {
                missingHeaders.add(header);
            }
        }

        if (!missingHeaders.isEmpty()) {
            throw new InvalidFileContentException(
                    "Arquivo inválido: colunas obrigatórias em falta no cabeçalho: "
                            + missingHeaders
            );
        }
    }

    // =====================================================================
    // CONVERSÃO DE TEXTOS
    // =====================================================================

    /*
     * Remove espaços nas pontas.
     * Devolve null quando o texto é nulo ou fica vazio.
     */
    public static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }

    /*
     * Converte um texto para Long.
     * Devolve null quando o campo está vazio.
     */
    public static Long parseLong(String value, String column) {
        String text = blankToNull(value);

        if (text == null) {
            return null;
        }

        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            throw new InvalidFileContentException(
                    "coluna '" + column + "': '" + text + "' não é um número válido."
            );
        }
    }

    /*
     * Converte uma data escrita no formato dd/MM/yyyy para LocalDate.
     * Devolve null quando o campo está vazio.
     * Datas inexistentes (ex.: 31/02/2024) são rejeitadas.
     */
    public static LocalDate parseDate(String value, String column) {
        String text = blankToNull(value);

        if (text == null) {
            return null;
        }

        try {
            return LocalDate.parse(text, DATE_FORMATTER);
        } catch (DateTimeParseException e) {
            throw new InvalidFileContentException(
                    "coluna '" + column + "': '" + text
                            + "' não é uma data válida (formato esperado: dd/MM/aaaa)."
            );
        }
    }

    /*
     * Converte o valor da coluna "Perfil" para uma constante de PersonRole.
     * O texto precisa corresponder ao nome de uma constante do enum
     * (maiúsculas/minúsculas são ignoradas).
     * Devolve null quando o campo está vazio.
     * Se o valor não existir, a mensagem lista os valores aceitos.
     */
    public static PersonRole parseRole(String value, String column) {
        String text = blankToNull(value);

        if (text == null) {
            return null;
        }

        try {
            return PersonRole.valueOf(text.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            // valueOf lança IllegalArgumentException quando o nome não existe no enum.
            throw new InvalidFileContentException(
                    "coluna '" + column + "': '" + text
                            + "' não é um perfil válido. Valores aceitos: "
                            + Arrays.toString(PersonRole.values())
            );
        }
    }
}