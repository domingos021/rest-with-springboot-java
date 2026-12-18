package com.dinisjovete.restwithspringbootjava.data.dto.serializer;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;

import java.io.IOException;

/*
 * Serializa o CPF mascarado no JSON de resposta, nunca completo (dado pessoal, LGPD).
 * Entrada: 11 dígitos (como fica no banco). Saída: ***.456.789-**
 * Se o valor não tiver 11 dígitos, mascara tudo: na dúvida, não expõe nada.
 */
public class CpfSerializer extends JsonSerializer<String> {

    @Override
    public void serialize(String cpf, JsonGenerator gen, SerializerProvider serializers)
            throws IOException {
        if (cpf == null || !cpf.matches("\\d{11}")) {
            gen.writeString("***.***.***-**");
            return;
        }
        gen.writeString("***." + cpf.substring(3, 6) + "." + cpf.substring(6, 9) + "-**");
    }
}