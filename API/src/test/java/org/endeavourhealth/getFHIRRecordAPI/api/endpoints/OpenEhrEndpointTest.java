package org.endeavourhealth.getFHIRRecordAPI.api.endpoints;

import org.endeavourhealth.getFHIRRecordAPI.api.process.validator.NhsNumberValidator;
import org.junit.Test;

import static org.junit.Assert.*;

public class OpenEhrEndpointTest {

    @Test
    public void testNullNhsNumberFailsValidation() {
        NhsNumberValidator.ValidationResult result = NhsNumberValidator.validate(null);
        assertFalse(result.isValid());
    }

    @Test
    public void testTooShortNhsNumberFailsValidation() {
        NhsNumberValidator.ValidationResult result = NhsNumberValidator.validate("123");
        assertFalse(result.isValid());
    }

    @Test
    public void testNonNumericNhsNumberFailsValidation() {
        NhsNumberValidator.ValidationResult result = NhsNumberValidator.validate("ABCDEFGHIJ");
        assertFalse(result.isValid());
    }

    @Test
    public void testInvalidCheckDigitFailsValidation() {
        NhsNumberValidator.ValidationResult result = NhsNumberValidator.validate("0000000001");
        assertFalse(result.isValid());
    }

    @Test
    public void testValidNhsNumberPassesValidation() {
        NhsNumberValidator.ValidationResult result = NhsNumberValidator.validate("0000000000");
        assertTrue(result.isValid());
    }

    @Test
    public void testNhsNumberWithSpacesFails() {
        NhsNumberValidator.ValidationResult result = NhsNumberValidator.validate("943 476 5909");
        assertFalse(result.isValid());
    }
}
