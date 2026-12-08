package org.endeavourhealth.getFHIRRecordAPI.api.resources;

import ca.uhn.fhir.context.FhirContext;
import org.endeavourhealth.getFHIRRecordAPI.common.dal.JDBCDAL;
import org.endeavourhealth.getFHIRRecordAPI.common.models.ConditionFull;
import org.hl7.fhir.dstu3.model.Bundle;
import org.hl7.fhir.dstu3.model.Condition;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

/**
 * HAPI FHIR DSTU3 3.8.0 (built for Java 8) on Java 21: build a resource with one of the app's builders, put it in a
 * bundle and encode / parse it the way FhirApi.parseBundle does.
 */
class HapiFhirOnJava21Test {

    @Test
    void aConditionBuildsEncodesAndParses() throws Exception {
        ConditionFull full = new ConditionFull()
                .setId(42)
                .setClinicalStatus("active")
                .setDate(new Date())
                .setCode("38341003")
                .setCodeURL("http://snomed.info/sct")
                .setName("Hypertension")
                .setProblem(true);
        JDBCDAL dal = new JDBCDAL() {
            @Override
            public String getDescriptionFromObservation(Long id) {
                return "Significant";
            }
        };

        Condition condition = org.endeavourhealth.getFHIRRecordAPI.api.resources.Condition.getConditionResource(full, dal);
        Bundle bundle = new Bundle().setType(Bundle.BundleType.COLLECTION);
        bundle.addEntry().setResource(condition);

        FhirContext ctx = FhirContext.forDstu3();
        String json = ctx.newJsonParser().setPrettyPrint(true).encodeResourceToString(bundle);
        assertTrue(json.contains("\"resourceType\": \"Bundle\""), json);
        assertTrue(json.contains("CareConnect-ProblemHeader-Condition-1"), json);
        assertTrue(json.contains("problem-list-item"), json);

        Bundle parsed = ctx.newJsonParser().parseResource(Bundle.class, json);
        Condition back = (Condition) parsed.getEntryFirstRep().getResource();
        assertEquals("Hypertension", back.getCode().getText());
        assertEquals(Condition.ConditionClinicalStatus.ACTIVE, back.getClinicalStatus());
    }
}
