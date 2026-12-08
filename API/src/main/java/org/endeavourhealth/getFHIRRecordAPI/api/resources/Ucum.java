package org.endeavourhealth.getFHIRRecordAPI.api.resources;

import org.hl7.fhir.dstu3.model.Quantity;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * UCUM for free-text GP units (VHP, 2026-12-08, docs/getrecord-fhir-r4.md step 4). The original builders claimed UCUM
 * ({@code system} {@value #SYSTEM}) for every unit, including free text that isn't UCUM. Now a quantity gets the UCUM
 * system and code only when its unit is in this whitelist; any other unit stays as {@code unit} text alone. Used by the
 * STU3 builders and the R4 adapter.
 */
public final class Ucum {

    private Ucum() {
    }

    public static final String SYSTEM = "http://unitsofmeasure.org";

    /**
     * Free-text GP units (lower case, spaces removed) → UCUM code. Units not listed stay as text without a system:
     * this is a whitelist, so a wrong UCUM claim can't get through.
     */
    private static final Map<String, String> CODES = new HashMap<>();

    static {
        String[][] pairs = {
                {"mmhg", "mm[Hg]"}, {"mm[hg]", "mm[Hg]"},
                {"mmol/l", "mmol/L"}, {"umol/l", "umol/L"}, {"µmol/l", "umol/L"}, {"nmol/l", "nmol/L"}, {"pmol/l", "pmol/L"},
                {"mmol/mol", "mmol/mol"}, {"mg/mmol", "mg/mmol"},
                {"g/l", "g/L"}, {"mg/l", "mg/L"}, {"g/dl", "g/dL"}, {"mg/dl", "mg/dL"},
                {"u/l", "U/L"}, {"iu/l", "[IU]/L"}, {"miu/l", "m[IU]/L"}, {"mu/l", "mU/L"},
                {"10*9/l", "10*9/L"}, {"x10^9/l", "10*9/L"}, {"10^9/l", "10*9/L"},
                {"10*12/l", "10*12/L"}, {"x10^12/l", "10*12/L"}, {"10^12/l", "10*12/L"},
                {"fl", "fL"}, {"pg", "pg"}, {"%", "%"}, {"l/l", "L/L"},
                {"ml/min/1.73m2", "mL/min/{1.73_m2}"}, {"ml/min/{1.73_m2}", "mL/min/{1.73_m2}"},
                {"kg", "kg"}, {"g", "g"}, {"mg", "mg"}, {"ug", "ug"}, {"mcg", "ug"}, {"microgram", "ug"},
                {"cm", "cm"}, {"m", "m"}, {"mm", "mm"},
                {"kg/m2", "kg/m2"}, {"kg/m^2", "kg/m2"},
                {"/min", "/min"}, {"bpm", "/min"}, {"beats/min", "/min"}, {"breaths/min", "/min"},
                {"degc", "Cel"}, {"°c", "Cel"}, {"cel", "Cel"},
                {"l", "L"}, {"ml", "mL"}, {"s", "s"}, {"sec", "s"},
        };
        for (String[] p : pairs) {
            CODES.put(p[0], p[1]);
        }
    }

    /** the UCUM code for a free-text unit, or null when the unit isn't known */
    public static String code(String unit) {
        if (unit == null) {
            return null;
        }
        return CODES.get(unit.trim().toLowerCase(Locale.ROOT).replace(" ", ""));
    }

    /** sets the unit text, plus the UCUM system and code when the unit is known */
    public static void setUnit(Quantity q, String unit) {
        q.setUnit(unit);
        String code = code(unit);
        if (code != null) {
            q.setSystem(SYSTEM).setCode(code);
        }
    }
}
