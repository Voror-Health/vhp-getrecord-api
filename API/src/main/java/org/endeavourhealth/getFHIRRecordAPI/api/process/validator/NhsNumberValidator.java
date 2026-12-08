package org.endeavourhealth.getFHIRRecordAPI.api.process.validator;

public class NhsNumberValidator {

    static final int[] WEIGHTS = {10, 9, 8, 7, 6, 5, 4, 3, 2};

    private NhsNumberValidator() {}

    public static ValidationResult validate(String nhsNumber) {
        if (nhsNumber == null) {
            return ValidationResult.invalid("NHS number is required");
        }

        String trimmed = nhsNumber.trim();

        if (trimmed.length() != 10) {
            return ValidationResult.invalid(
                "NHS number must be exactly 10 digits, got " + trimmed.length());
        }

        for (int i = 0; i < trimmed.length(); i++) {
            if (!Character.isDigit(trimmed.charAt(i))) {
                return ValidationResult.invalid(
                    "NHS number must contain only numeric digits");
            }
        }

        int checkDigit = Integer.parseInt(trimmed.substring(9, 10));
        int computed = computeCheckDigit(trimmed);

        if (computed == -1) {
            return ValidationResult.invalid(
                "NHS number failed Modulo 11 check digit validation (result 10 is invalid)");
        }

        if (computed != checkDigit) {
            return ValidationResult.invalid(
                "NHS number failed check digit validation (expected " + computed + ", got " + checkDigit + ")");
        }

        return ValidationResult.valid();
    }

    static int computeCheckDigit(String nhsNumber) {
        int sum = 0;
        for (int i = 0; i < 9; i++) {
            int digit = Character.getNumericValue(nhsNumber.charAt(i));
            sum += digit * WEIGHTS[i];
        }

        int remainder = sum % 11;
        int checkDigit = 11 - remainder;

        if (checkDigit == 11) {
            checkDigit = 0;
        }

        if (checkDigit == 10) {
            return -1;
        }

        return checkDigit;
    }

    public static class ValidationResult {
        private final boolean valid;
        private final String message;

        private ValidationResult(boolean valid, String message) {
            this.valid = valid;
            this.message = message;
        }

        public static ValidationResult valid() {
            return new ValidationResult(true, null);
        }

        public static ValidationResult invalid(String message) {
            return new ValidationResult(false, message);
        }

        public boolean isValid() {
            return valid;
        }

        public String getMessage() {
            return message;
        }
    }
}
