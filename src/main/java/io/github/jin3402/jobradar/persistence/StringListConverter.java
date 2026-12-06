package io.github.jin3402.jobradar.persistence;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.List;

/** List<String> ↔ JSON 문자열 컬럼. 기술·근거 목록은 검색 대상이 아니라 표시용이라 별도 테이블로 나누지 않았다. */
@Converter
public class StringListConverter implements AttributeConverter<List<String>, String> {
    private static final ObjectMapper JSON = new ObjectMapper();

    @Override
    public String convertToDatabaseColumn(List<String> list) {
        try {
            return JSON.writeValueAsString(list == null ? List.of() : list);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    @Override
    public List<String> convertToEntityAttribute(String db) {
        if (db == null || db.isBlank()) return List.of();
        try {
            return JSON.readValue(db, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }
}
