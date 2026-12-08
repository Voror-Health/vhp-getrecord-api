package org.endeavourhealth.getFHIRRecordAPI.api.process.validator;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.endeavourhealth.getFHIRRecordAPI.api.process.validator.NhsNumberCheck.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** run_mode.nhs_number_check: how strictly NHS numbers are checked, never relaxed in live mode. */
class NhsNumberCheckTest {

    private static final String VALID = "9434765919";
    private static final String BAD_CHECK_DIGIT = "9434765918";

    @AfterEach
    void restore() {
        NhsNumberCheck.useRunModeForTest(null);
    }

    private static void runMode(String json) {
        NhsNumberCheck.useRunModeForTest(() -> {
            try {
                return json == null ? null : new ObjectMapper().readTree(json);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    @Test
    void theFullCheckIsTheDefault() {
        runMode(null);
        assertEquals(Level.CHECKSUM, NhsNumberCheck.level());
        runMode("{\"mode\":\"demo\"}");
        assertEquals(Level.CHECKSUM, NhsNumberCheck.level());
        assertTrue(NhsNumberCheck.validate(VALID).isValid());
        assertFalse(NhsNumberCheck.validate(BAD_CHECK_DIGIT).isValid());
    }

    @Test
    void formatSkipsOnlyTheCheckDigit() {
        runMode("{\"mode\":\"demo\",\"nhs_number_check\":\"format\"}");
        assertEquals(Level.FORMAT, NhsNumberCheck.level());
        assertTrue(NhsNumberCheck.validate(BAD_CHECK_DIGIT).isValid());
        assertTrue(NhsNumberCheck.validate(" " + BAD_CHECK_DIGIT + " ").isValid());
        assertFalse(NhsNumberCheck.validate("123").isValid());
        assertFalse(NhsNumberCheck.validate("94347659AB").isValid());
        assertFalse(NhsNumberCheck.validate(null).isValid());
    }

    @Test
    void offAcceptsAnythingNotBlank() {
        runMode("{\"mode\":\"test\",\"nhs_number_check\":\"OFF\"}");
        assertEquals(Level.OFF, NhsNumberCheck.level());
        assertTrue(NhsNumberCheck.validate("123").isValid());
        assertTrue(NhsNumberCheck.validate(BAD_CHECK_DIGIT).isValid());
        assertFalse(NhsNumberCheck.validate(" ").isValid());
        assertFalse(NhsNumberCheck.validate(null).isValid());
    }

    @Test
    void liveModeAlwaysGetsTheFullCheck() {
        runMode("{\"mode\":\"live\",\"nhs_number_check\":\"off\"}");
        assertEquals(Level.CHECKSUM, NhsNumberCheck.level());
        assertFalse(NhsNumberCheck.validate(BAD_CHECK_DIGIT).isValid());
        runMode("{\"mode\":\" LIVE \",\"nhs_number_check\":\"format\"}");
        assertEquals(Level.CHECKSUM, NhsNumberCheck.level());
    }

    @Test
    void anUnknownValueOrAnUnreadableRowMeansTheFullCheck() {
        runMode("{\"mode\":\"demo\",\"nhs_number_check\":\"sometimes\"}");
        assertEquals(Level.CHECKSUM, NhsNumberCheck.level());
        NhsNumberCheck.useRunModeForTest(() -> {
            throw new IllegalStateException("no config DB");
        });
        assertEquals(Level.CHECKSUM, NhsNumberCheck.level());
    }
}
