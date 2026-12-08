package org.endeavourhealth.getFHIRRecordAPI.api.process.validator;

import com.fasterxml.jackson.databind.JsonNode;
import org.endeavourhealth.common.config.ConfigManager;
import org.endeavourhealth.getFHIRRecordAPI.api.process.validator.NhsNumberValidator.ValidationResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;
import java.util.function.Supplier;

/**
 * How strictly the endpoints check the NHS number they are given (VHP addition, 2026-12-07), set in the
 * {@code run_mode} config row with {@code nhs_number_check}:
 * <ul>
 *     <li>{@code "checksum"} (the default, and what the original always did): 10 digits with a valid Modulo 11 check
 *     digit ({@link NhsNumberValidator});</li>
 *     <li>{@code "format"}: 10 digits, check digit not checked;</li>
 *     <li>{@code "off"}: anything that isn't blank (synthetic test data often has made-up NHS numbers).</li>
 * </ul>
 * <p>Relaxing the check is for test and demo systems only: when {@code run_mode.mode} is {@code "live"} the setting is
 * ignored (and logged) and the full check applies. A missing or unreadable row also means the full check.</p>
 *
 * <pre>
 * {"mode": "demo", "useDSM": true, "nhs_number_check": "off", "config_mappings": [...]}
 * </pre>
 */
public final class NhsNumberCheck {
    private static final Logger LOG = LoggerFactory.getLogger(NhsNumberCheck.class);

    public static final String CONFIG_ID = "run_mode";
    public static final String SETTING = "nhs_number_check";
    public static final String LIVE_MODE = "live";

    public enum Level { CHECKSUM, FORMAT, OFF }

    private static volatile Supplier<JsonNode> runMode = NhsNumberCheck::readRunMode;
    private static volatile String lastWarning;

    private NhsNumberCheck() {
    }

    /** Checks an NHS number at the level the run_mode row asks for. */
    public static ValidationResult validate(String nhsNumber) {
        return validate(nhsNumber, level());
    }

    static ValidationResult validate(String nhsNumber, Level level) {
        switch (level) {
            case OFF:
                return nhsNumber == null || nhsNumber.isBlank()
                        ? ValidationResult.invalid("NHS number is required")
                        : ValidationResult.valid();
            case FORMAT:
                if (nhsNumber == null) {
                    return ValidationResult.invalid("NHS number is required");
                }
                String trimmed = nhsNumber.trim();
                return trimmed.length() == 10 && trimmed.chars().allMatch(Character::isDigit)
                        ? ValidationResult.valid()
                        : ValidationResult.invalid("NHS number must be exactly 10 digits");
            default:
                return NhsNumberValidator.validate(nhsNumber);
        }
    }

    /** The level in force: the row's setting, except that a live system always gets the full check. */
    public static Level level() {
        JsonNode row;
        try {
            row = runMode.get();
        } catch (RuntimeException e) {
            warnOnce("run_mode could not be read (" + e.getMessage() + "): NHS numbers get the full check");
            return Level.CHECKSUM;
        }
        if (row == null || !row.hasNonNull(SETTING)) {
            return Level.CHECKSUM;
        }
        String value = row.get(SETTING).asText("").trim().toUpperCase(Locale.ROOT);
        Level wanted;
        try {
            wanted = Level.valueOf(value);
        } catch (IllegalArgumentException e) {
            warnOnce("run_mode." + SETTING + " '" + row.get(SETTING).asText() + "' is not checksum, format or off:"
                    + " NHS numbers get the full check");
            return Level.CHECKSUM;
        }
        String mode = row.path("mode").asText("");
        if (wanted != Level.CHECKSUM && LIVE_MODE.equalsIgnoreCase(mode.trim())) {
            warnOnce("run_mode." + SETTING + " is '" + value.toLowerCase(Locale.ROOT) + "' but mode is live:"
                    + " ignored, NHS numbers get the full check");
            return Level.CHECKSUM;
        }
        return wanted;
    }

    private static JsonNode readRunMode() {
        try {
            return ConfigManager.getConfigurationAsJson(CONFIG_ID);
        } catch (Exception e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    private static void warnOnce(String message) {
        if (!message.equals(lastWarning)) {
            lastWarning = message;
            LOG.warn(message);
        }
    }

    /** Tests: where the run_mode row comes from (null restores the config DB). */
    static void useRunModeForTest(Supplier<JsonNode> source) {
        runMode = source == null ? NhsNumberCheck::readRunMode : source;
        lastWarning = null;
    }
}
