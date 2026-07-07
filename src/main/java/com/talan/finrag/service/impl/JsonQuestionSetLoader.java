package com.talan.finrag.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.talan.finrag.dto.FinancialTestCase;
import com.talan.finrag.dto.FinancialTestSuite;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Charge un jeu de questions de benchmark depuis un fichier JSON
 * (voir {@link com.talan.finrag.dto.FinancialTestSuite}).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JsonQuestionSetLoader {

    private final ObjectMapper objectMapper;

    public List<FinancialTestCase> load(InputStream questionsJson) throws IOException {
        byte[] bytes = questionsJson.readAllBytes();
        String text = decodeAsText(bytes);
        try {
            return objectMapper.readValue(text, FinancialTestSuite.class).cases();
        } catch (JsonProcessingException e) {
            String hint = text.startsWith("%PDF")
                    ? " Le contenu reçu est un PDF, pas un JSON : vérifiez le champ 'questionsFile' dans la requête."
                    : "";
            throw new IllegalArgumentException("Le fichier 'questionsFile' n'est pas un JSON valide." + hint, e);
        }
    }

    private String decodeAsText(byte[] bytes) {
        CharsetDecoder strictUtf8Decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        try {
            return strictUtf8Decoder.decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            log.warn("Fichier de questions non encodé en UTF-8, ré-interprétation en Windows-1252");
            return new String(bytes, Charset.forName("windows-1252"));
        }
    }
}
