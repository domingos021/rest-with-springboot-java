package com.dinisjovete.restwithspringbootjava.csv_excel.file_importer.impl;

import com.dinisjovete.restwithspringbootjava.csv_excel.file_importer.contract.FileImporter;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonDTOV2;
import com.dinisjovete.restwithspringbootjava.exception.excel_csv.InvalidFileContentException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.io.input.BOMInputStream;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.dinisjovete.restwithspringbootjava.csv_excel.file_importer.impl.util.PersonImportSupport.*;

@Component
public class CsvImporter implements FileImporter {

    /*
     * Separador de colunas do arquivo.
     * Atenção: o Excel em português costuma exportar CSV com ';'.
     * Se os arquivos vierem do Excel, troque para ';'.
     *
     * Os nomes das colunas, o formato de data e as conversões (ID, data, perfil)
     * ficam em PersonImportSupport, porque o XlsxImporter usa as mesmas regras.
     */
    private static final char DELIMITER = ',';

    // =====================================================================
    // PONTO DE ENTRADA
    // =====================================================================
    /*
     *  Esse é o ponto de entrada da importação:
     * recebe um InputStream, que representa o conteúdo do arquivo;
     * pode lançar IOException se houver um problema ao ler o arquivo;
     * devolve uma lista de pessoas importadas.
     */
    @Override
    public List<PersonDTOV2> importFile(InputStream inputStream) throws IOException {

        /*
         * PASSO 1 - Configurar o formato do CSV:
         * - define o separador de colunas;
         * - usa a primeira linha como cabeçalho;
         * - ignora essa linha ao percorrer os registros;
         * - ignora linhas vazias;
         * - remove espaços no início e no fim dos valores.
         *
         * get() obtém o CSVFormat configurado. Nesta versão da biblioteca,
         * build() está depreciado.
         */
        CSVFormat format = CSVFormat.Builder.create()
                //Aqui o código define como interpretar o arquivo
                .setDelimiter(DELIMITER)
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .get();  //cria o CSVFormat configurado.

        /*
          Passo 2: abrir o arquivo
         * PASSO 2 - Abrir o arquivo como texto UTF-8, sem o BOM.
         * O Excel grava "CSV UTF-8" com um BOM (bytes invisíveis no início).
         * Sem removê-lo, o nome da primeira coluna chegaria como
         * "﻿ID_usuário" e a coluna não seria encontrada.
         * O BOMInputStream descarta o BOM quando ele existe.
         *
         * O try-with-resources garante que o parser (e o leitor por baixo)
         * seja fechado no final, mesmo que aconteça um erro. Fechar o parser
         * também fecha o InputStream recebido; isso é seguro porque
         * fechar duas vezes não causa problema.
         */
        try (CSVParser analisadorCsv = format.parse(
                new InputStreamReader(
                        BOMInputStream.builder().setInputStream(inputStream).get(),
                        StandardCharsets.UTF_8))) {

            /*
              Passo 3: validar o cabeçalho
             * PASSO 3 - Validar o cabeçalho ANTES de ler as linhas.
             *  getHeaderMap() obtém os nomes das colunas e suas posições.
             * getHeaderMap() é null quando o arquivo não tem nenhuma linha.
             * Se não houver cabeçalho, headerMap pode ser null, então o código passa null para a validação, que deve  tratar esse case.
             * headerMap.keySet() pega apenas os nomes.
             * validateHeaders(...) verifica se estão presentes as colunas exigidas pelo importador.
             */
            Map<String, Integer> headerMap = analisadorCsv.getHeaderMap();
            validateHeaders(headerMap == null ? null : headerMap.keySet());

            /*
              Passo 4: converter as linhas
             * PASSO 4 - Converter os registros em uma lista de PersonDTOV2.
             * getRecords() lê todas as linhas de dados do arquivo; cada
             * CSVRecord representa uma linha, com valores acessíveis
             * pelos nomes das colunas.
             */
            return parseRecordsToPersonDTOs(analisadorCsv.getRecords());
        }
    }

    // =====================================================================
    // CONVERSÃO DAS LINHAS
    // =====================================================================

    /*
     * Percorre os registros do CSV e cria um PersonDTOV2 para cada linha.
     * Se uma linha for inválida, o erro informa o número do registro,
     * para que o usuário saiba exatamente onde corrigir.
     */
    private List<PersonDTOV2> parseRecordsToPersonDTOs(List<CSVRecord> records) {

        List<PersonDTOV2> people = new ArrayList<>();

        for (int i = 0; i < records.size(); i++) {
            CSVRecord record = records.get(i);

            try {
                people.add(toPersonDTO(record));
            } catch (InvalidFileContentException e) {
                // Acrescenta a posição do erro e mantém a causa original.
                throw new InvalidFileContentException(
                        "Erro no registro " + record.getRecordNumber()
                                + ": " + e.getMessage(),
                        e
                );
            }
        }

        return people;
    }

    /*
     * Converte UMA linha do CSV em um PersonDTOV2.
     * Os valores são obtidos pelos nomes dos cabeçalhos.
     */
    private PersonDTOV2 toPersonDTO(CSVRecord record) {

        // Linha com mais ou menos colunas que o cabeçalho está malformada.
        if (!record.isConsistent()) {
            throw new InvalidFileContentException(
                    "a linha tem um número de colunas diferente do cabeçalho."
            );
        }

        PersonDTOV2 person = new PersonDTOV2();

        // Dados de identificação
        person.setId(parseLong(record.get(COL_ID), COL_ID));
        person.setFirstName(getText(record, COL_FIRST_NAME));
        person.setLastName(getText(record, COL_LAST_NAME));
        person.setBirthDate(parseDate(record.get(COL_BIRTH_DATE), COL_BIRTH_DATE));
        person.setCpf(getText(record, COL_CPF));

        // Dados de contato
        person.setPhone(getText(record, COL_PHONE));
        person.setEmail(getText(record, COL_EMAIL));
        person.setAddress(getText(record, COL_ADDRESS));

        // Dados de perfil
        person.setGender(getText(record, COL_GENDER));
        person.setRole(parseRole(record.get(COL_ROLE), COL_ROLE));

        // Avatar (coluna opcional): vazio ou ausente vira null.
        person.setAvatar(getText(record, COL_AVATAR));

        // Indica se há um avatar informado no arquivo.
        person.setAvatarAvailable(person.getAvatar() != null);

        return person;
    }

    // =====================================================================
    // LEITURA DE CAMPOS
    // =====================================================================

    /*
     * Lê um campo de texto da linha.
     * Devolve null quando a coluna não existe (caso do Avatar, que é opcional)
     * ou quando o valor está vazio. Mantém o mesmo comportamento do XlsxImporter.
     */
    private String getText(CSVRecord record, String column) {
        if (!record.isMapped(column)) {
            return null;
        }

        return blankToNull(record.get(column));
    }
}
