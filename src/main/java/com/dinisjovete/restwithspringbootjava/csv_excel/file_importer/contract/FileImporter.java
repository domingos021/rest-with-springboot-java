package com.dinisjovete.restwithspringbootjava.csv_excel.file_importer.contract;

import com.dinisjovete.restwithspringbootjava.data.dto.person.v2.PersonDTOV2;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

public interface FileImporter {

    // Recebe um fluxo de entrada e devolve uma lista de pessoas.
    List<PersonDTOV2> importFile(InputStream inputStream) throws IOException;
}
