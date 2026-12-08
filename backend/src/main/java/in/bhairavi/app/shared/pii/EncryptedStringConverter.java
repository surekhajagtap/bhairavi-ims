package in.bhairavi.app.shared.pii;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import org.springframework.stereotype.Component;

/**
 * JPA converter for PII columns (Aadhaar, PAN, bank account numbers): encrypted on write, decrypted on read.
 * Use with {@code @Convert(converter = EncryptedStringConverter.class)} on a {@code text} column. Hibernate gets
 * this Spring bean through Spring Boot's bean container, so the key is injected.
 */
@Component
@Converter
public class EncryptedStringConverter implements AttributeConverter<String, String> {

    private final PiiCipher cipher;

    public EncryptedStringConverter(PiiCipher cipher) {
        this.cipher = cipher;
    }

    @Override
    public String convertToDatabaseColumn(String attribute) {
        return cipher.encrypt(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        return cipher.decrypt(dbData);
    }
}
