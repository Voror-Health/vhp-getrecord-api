package org.endeavourhealth.getFHIRRecordAPI.api.openehr.builders;

import org.endeavourhealth.getFHIRRecordAPI.common.models.openehr.*;
import java.text.SimpleDateFormat;
import java.util.Date;

public class DvTypeBuilder {

    public static String codeSystemToValueSet(String codeSystemUrl) {
        if (codeSystemUrl == null || codeSystemUrl.isEmpty()) {
            return "Unknown Ontology";
        }
        if (codeSystemUrl.contains("snomed")) {
            return "SNOMED-CT";
        } else if (codeSystemUrl.contains("readv2")) {
            return "Read2";
        } else if (codeSystemUrl.contains("ctv3")) {
            return "Read3";
        } else if (codeSystemUrl.contains("emis_local")) {
            return "EMIS Local";
        } else if (codeSystemUrl.contains("opcs")) {
            return "OPCS-4";
        } else if (codeSystemUrl.contains("icd10")) {
            return "ICD-10";
        } else if (codeSystemUrl.contains("tpp_local")) {
            return "TPP Local";
        } else if (codeSystemUrl.contains("barts")) {
            return "Barts Cerner";
        }
        return "Unknown Ontology";
    }

    public static RmDvText text(String value) {
        if (value == null || value.isEmpty()) return new RmDvText("Not specified");
        return new RmDvText(value);
    }

    public static RmDvCodedText codedText(String display, String code) {
        RmDvCodedText ct = new RmDvCodedText();
        ct.value = (display != null && !display.isEmpty()) ? display : "Not specified";
        if (code != null && !code.isEmpty()) {
            ct.definingCode = new RmDvCodedText.DefiningCode("Unknown Ontology", code);
        }
        return ct;
    }

    public static RmDvCodedText codedText(String display, String code, String valueSet) {
        RmDvCodedText ct = new RmDvCodedText();
        ct.value = (display != null && !display.isEmpty()) ? display : "Not specified";
        if (code != null && !code.isEmpty()) {
            ct.definingCode = new RmDvCodedText.DefiningCode(valueSet != null ? valueSet : "Unknown Ontology", code);
        }
        return ct;
    }

    public static RmDvQuantity quantity(Double magnitude, String units) {
        if (magnitude == null) return null;
        return new RmDvQuantity(magnitude, units);
    }

    public static RmDvDateTime dateTime(Date date) {
        if (date == null) return null;
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX");
        return new RmDvDateTime(fmt.format(date));
    }

    public static RmDvDateTime dateTime(String dateStr) {
        if (dateStr == null || dateStr.isEmpty()) return null;
        try {
            SimpleDateFormat in = new SimpleDateFormat("dd-MMM-yyyy");
            Date d = in.parse(dateStr);
            SimpleDateFormat out = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX");
            return new RmDvDateTime(out.format(d));
        } catch (Exception e) {
            return new RmDvDateTime(dateStr);
        }
    }

    public static RmDvBoolean booleanVal(Boolean value) {
        if (value == null) return null;
        return new RmDvBoolean(value);
    }

    public static RmDvBoolean booleanVal(int value) {
        return new RmDvBoolean(value == 1);
    }

    public static RmDvIdentifier identifier(String id, String type, String issuer) {
        RmDvIdentifier ident = new RmDvIdentifier();
        ident.identifier = id;
        ident.type = type;
        ident.issuer = issuer;
        return ident;
    }

    public static RmDvCodedText language() {
        RmDvCodedText ct = new RmDvCodedText();
        ct.value = "en";
        ct.definingCode = new RmDvCodedText.DefiningCode("IANA subtag-registry", "en");
        return ct;
    }

    public static RmDvCodedText encoding() {
        RmDvCodedText ct = new RmDvCodedText();
        ct.value = "UTF-8";
        ct.definingCode = new RmDvCodedText.DefiningCode("IANA character-repertoire", "UTF-8");
        return ct;
    }

    public static RmPartySelf partySelf() {
        return new RmPartySelf();
    }

    public static RmPartyIdentified partyIdentified(String name) {
        RmPartyIdentified p = new RmPartyIdentified();
        p.name = name;
        return p;
    }

    public static RmPartyIdentified partyIdentified(String name, String externalId) {
        RmPartyIdentified p = partyIdentified(name);
        if (externalId != null && !externalId.isEmpty()) {
            p.externalRef = identifier(externalId, "external", "compassV2");
        }
        return p;
    }
}
