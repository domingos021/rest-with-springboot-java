package com.dinisjovete.restwithspringbootjava.csv_excel.file_importer.impl;

import com.dinisjovete.restwithspringbootjava.csv_excel.file_importer.contract.FileImporter;
import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonDTOV2;
import com.dinisjovete.restwithspringbootjava.exception.excel_csv.InvalidFileContentException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.dinisjovete.restwithspringbootjava.csv_excel.file_importer.impl.util.PersonImportSupport.*;

@Component
public class XlsxImporter implements FileImporter {

    /*
     * A primeira planilha do arquivo é a única lida.
     * A primeira linha dela (índice 0) é o cabeçalho; os dados começam na seguinte.
     * Os índices do Apache POI começam em 0.
     *
     * Os nomes das colunas, o formato de data e as conversões (ID, data, perfil)
     * ficam em PersonImportSupport, porque o CsvImporter usa as mesmas regras.
     */
    private static final int SHEET_INDEX = 0;
    private static final int HEADER_ROW_INDEX = 0;

    // =====================================================================
    // PONTO DE ENTRADA
    // =====================================================================

    @Override
    public List<PersonDTOV2> importFile(InputStream inputStream) throws IOException {

        /*
         * PASSO 1 - Abrir o arquivo .xlsx.
         * O try-with-resources fecha o Workbook (e libera a memória e os
         * arquivos temporários do POI) mesmo que aconteça um erro.
         */
        try (Workbook workbook = openWorkbook(inputStream)) {

            /*
             * PASSO 2 - Obter a planilha.
             * Um arquivo sem nenhuma planilha não tem o que importar.
             */
            if (workbook.getNumberOfSheets() == 0) {
                throw new InvalidFileContentException(
                        "Arquivo inválido: o arquivo não tem nenhuma planilha."
                );
            }

            Sheet sheet = workbook.getSheetAt(SHEET_INDEX);

            /*
             * PASSO 3 - Preparar os leitores de células.
             * - DataFormatter lê qualquer célula (texto, número, fórmula)
             *   como o Excel a mostra na tela. Usa Locale.ROOT para não
             *   depender da configuração regional do servidor.
             * - FormulaEvaluator calcula as fórmulas, para ler o resultado
             *   e não o texto da fórmula.
             */
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();

            /*
             * PASSO 4 - Ler o cabeçalho e validar ANTES de ler as linhas.
             * O mapa associa o nome de cada coluna à sua posição, para
             * podermos ler os valores pelo nome (como no CsvImporter).
             */
            Map<String, Integer> headerMap = readHeaderMap(sheet, formatter, evaluator);
            validateHeaders(headerMap.keySet());

            RowReader reader = new RowReader(headerMap, formatter, evaluator);

            /*
             * PASSO 5 - Converter as linhas de dados em PersonDTOV2.
             */
            return parseRowsToPersonDTOs(sheet, reader);
        }
    }

    // =====================================================================
    // ABERTURA DO ARQUIVO
    // =====================================================================

    /*
     * Abre o arquivo como .xlsx.
     * Um arquivo corrompido ou que não é um .xlsx (por exemplo, um .txt
     * renomeado) é rejeitado com uma mensagem clara, em vez de um erro
     * interno da biblioteca.
     *
     * Atenção: o POI relata arquivos inválidos de formas diferentes. Os erros
     * de leitura (IOException) continuam subindo, pois indicam falha real
     * do servidor. Teste com um arquivo inválido para confirmar o status HTTP.
     */
    private Workbook openWorkbook(InputStream inputStream) throws IOException {
        try {
            return new XSSFWorkbook(inputStream);
        } catch (RuntimeException e) {
            throw new InvalidFileContentException(
                    "Arquivo inválido: não foi possível ler o arquivo como .xlsx.", e
            );
        }
    }

    // =====================================================================
    // CABEÇALHO
    // =====================================================================

    /*
     * Lê a linha de cabeçalho e devolve "nome da coluna -> posição".
     * Células vazias são ignoradas e nomes repetidos são rejeitados,
     * porque não haveria como saber qual das colunas usar.
     * Devolve um mapa vazio quando a planilha não tem cabeçalho.
     */
    private Map<String, Integer> readHeaderMap(
            Sheet sheet,
            DataFormatter formatter,
            FormulaEvaluator evaluator
    ) {
        Map<String, Integer> headerMap = new LinkedHashMap<>();

        Row headerRow = sheet.getRow(HEADER_ROW_INDEX);

        if (headerRow == null) {
            return headerMap;
        }

        // getLastCellNum() é o índice da última célula + 1 (ou -1 se a linha não tem células).
        for (int c = 0; c < headerRow.getLastCellNum(); c++) {
            Cell cell = headerRow.getCell(c);

            if (cell == null) {
                continue;
            }

            String name = blankToNull(formatter.formatCellValue(cell, evaluator));

            if (name == null) {
                continue;
            }

            if (headerMap.containsKey(name)) {
                throw new InvalidFileContentException(
                        "Arquivo inválido: a coluna '" + name + "' aparece repetida no cabeçalho."
                );
            }

            headerMap.put(name, c);
        }

        return headerMap;
    }

    // =====================================================================
    // CONVERSÃO DAS LINHAS
    // =====================================================================

    /*
     * Percorre as linhas de dados e cria um PersonDTOV2 para cada uma.
     * Linhas totalmente vazias são ignoradas (como o setIgnoreEmptyLines do CSV).
     * Se uma linha for inválida, o erro informa o número dela como aparece no
     * Excel, para que o usuário saiba exatamente onde corrigir.
     */
    private List<PersonDTOV2> parseRowsToPersonDTOs(Sheet sheet, RowReader reader) {

        List<PersonDTOV2> people = new ArrayList<>();

        // getLastRowNum() é o índice da última linha com conteúdo.
        for (int i = HEADER_ROW_INDEX + 1; i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);

            if (row == null || reader.isEmpty(row)) {
                continue;
            }

            try {
                people.add(toPersonDTO(row, reader));
            } catch (InvalidFileContentException e) {
                // O índice começa em 0, mas o Excel numera as linhas a partir de 1.
                throw new InvalidFileContentException(
                        "Erro na linha " + (i + 1) + ": " + e.getMessage(),
                        e
                );
            }
        }

        return people;
    }

    /*
     * Converte UMA linha da planilha em um PersonDTOV2.
     * Os valores são obtidos pelos nomes dos cabeçalhos.
     */
    private PersonDTOV2 toPersonDTO(Row row, RowReader reader) {

        PersonDTOV2 person = new PersonDTOV2();

        // Dados de identificação
        person.setId(readLong(row, reader, COL_ID));
        person.setFirstName(reader.getText(row, COL_FIRST_NAME));
        person.setLastName(reader.getText(row, COL_LAST_NAME));
        person.setBirthDate(readDate(row, reader, COL_BIRTH_DATE));
        person.setCpf(reader.getText(row, COL_CPF));

        // Dados de contato
        person.setPhone(reader.getText(row, COL_PHONE));
        person.setEmail(reader.getText(row, COL_EMAIL));
        person.setAddress(reader.getText(row, COL_ADDRESS));

        // Dados de perfil
        person.setGender(reader.getText(row, COL_GENDER));
        person.setRole(parseRole(reader.getText(row, COL_ROLE), COL_ROLE));

        // Avatar (coluna opcional): vazio ou ausente vira null.
        person.setAvatar(reader.getText(row, COL_AVATAR));

        // Indica se há um avatar informado no arquivo.
        person.setAvatarAvailable(person.getAvatar() != null);

        return person;
    }

    // =====================================================================
    // LEITURA DE CÉLULAS ESPECIAIS (número e data)
    // =====================================================================

    /*
     * Lê o ID.
     * No Excel, o ID costuma ser uma célula NUMÉRICA (o POI devolve double),
     * mas também pode vir como texto. Os dois casos são aceitos.
     * Um número com casas decimais (ex.: 1,5) é rejeitado.
     */
    private Long readLong(Row row, RowReader reader, String column) {
        Cell cell = reader.getCell(row, column);

        if (cell == null) {
            return null;
        }

        if (reader.getEffectiveType(cell) == CellType.NUMERIC) {
            double number = cell.getNumericCellValue();

            if (number != Math.rint(number)) {
                throw new InvalidFileContentException(
                        "coluna '" + column + "': '" + number + "' não é um número inteiro."
                );
            }

            return (long) number;
        }

        return parseLong(reader.getText(row, column), column);
    }

    /*
     * Lê a data de nascimento.
     * No Excel, uma data é normalmente uma célula NUMÉRICA formatada como data.
     * Ler o texto mostrado seria arriscado, porque o formato depende da
     * configuração regional (pode virar 12/31/90). Por isso, uma célula de
     * data é lida direto como data.
     * Se a célula for texto, usa o formato dd/MM/yyyy, como no CSV.
     */
    private LocalDate readDate(Row row, RowReader reader, String column) {
        Cell cell = reader.getCell(row, column);

        if (cell == null) {
            return null;
        }

        if (reader.getEffectiveType(cell) == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalDate();
        }

        return parseDate(reader.getText(row, column), column);
    }

    // =====================================================================
    // LEITOR DE LINHAS
    // =====================================================================

    /*
     * Agrupa o que é necessário para ler as células de uma linha pelo NOME
     * da coluna: o mapa do cabeçalho e os leitores do POI.
     * Evita passar esses três objetos para cada método.
     */
    private static final class RowReader {

        private final Map<String, Integer> headerMap;
        private final DataFormatter formatter;
        private final FormulaEvaluator evaluator;

        private RowReader(
                Map<String, Integer> headerMap,
                DataFormatter formatter,
                FormulaEvaluator evaluator
        ) {
            this.headerMap = headerMap;
            this.formatter = formatter;
            this.evaluator = evaluator;
        }

        /*
         * Devolve a célula da coluna, ou null quando a coluna não existe
         * na planilha (Avatar, que é opcional) ou a célula está vazia.
         */
        private Cell getCell(Row row, String column) {
            Integer index = headerMap.get(column);

            if (index == null) {
                return null;
            }

            return row.getCell(index);
        }

        /*
         * Lê a célula como texto, do jeito que o Excel a mostra.
         * Devolve null quando a coluna não existe ou o valor está vazio.
         */
        private String getText(Row row, String column) {
            Cell cell = getCell(row, column);

            if (cell == null) {
                return null;
            }

            return blankToNull(formatter.formatCellValue(cell, evaluator));
        }

        /*
         * Tipo real do valor da célula.
         * Numa célula com fórmula, o tipo é FORMULA; o que interessa é o tipo
         * do resultado calculado (texto, número...).
         */
        private CellType getEffectiveType(Cell cell) {
            if (cell.getCellType() == CellType.FORMULA) {
                return cell.getCachedFormulaResultType();
            }

            return cell.getCellType();
        }

        /*
         * Indica se a linha não tem nenhum valor preenchido.
         * Uma linha pode existir na planilha só por causa de formatação.
         */
        private boolean isEmpty(Row row) {
            for (int c = 0; c < row.getLastCellNum(); c++) {
                Cell cell = row.getCell(c);

                if (cell != null && blankToNull(formatter.formatCellValue(cell, evaluator)) != null) {
                    return false;
                }
            }

            return true;
        }
    }
}