package com.dinisjovete.restwithspringbootjava.csv_excel.file_importer.factory;

import com.dinisjovete.restwithspringbootjava.csv_excel.file_importer.contract.FileImporter;
import com.dinisjovete.restwithspringbootjava.csv_excel.file_importer.impl.CsvImporter;
import com.dinisjovete.restwithspringbootjava.csv_excel.file_importer.impl.XlsxImporter;
import com.dinisjovete.restwithspringbootjava.exception.excel_csv.UnsupportedFileFormatException;
import org.springframework.stereotype.Component;

@Component
public class FileImporterFactory {

    private final XlsxImporter xlsxImporter;
    private final CsvImporter csvImporter;

    public FileImporterFactory(
            XlsxImporter xlsxImporter,
            CsvImporter csvImporter
    ) {
        this.xlsxImporter = xlsxImporter;
        this.csvImporter = csvImporter;
    }

    public FileImporter getFileImporter(String fileName) {
        if (fileName.endsWith(".xlsx")) {
            return xlsxImporter;
        } else if (fileName.endsWith(".csv")) {
            return csvImporter;
        } else {
            throw new UnsupportedFileFormatException(fileName);
        }
    }
}