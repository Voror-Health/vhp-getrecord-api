package org.endeavourhealth.getFHIRRecordAPI.api.resources;

import ca.uhn.fhir.context.FhirContext;
import org.endeavourhealth.getFHIRRecordAPI.api.process.PalantirBundleMapper;
import org.endeavourhealth.getFHIRRecordAPI.common.models.ConditionFull;
import org.endeavourhealth.getFHIRRecordAPI.common.models.ObservationFull;
import org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus;
import org.hl7.fhir.dstu3.model.Bundle;
import org.hl7.fhir.dstu3.model.CodeType;
import org.hl7.fhir.dstu3.model.ContactPoint.ContactPointSystem;
import org.hl7.fhir.dstu3.model.Extension;
import org.hl7.fhir.dstu3.model.MedicationRequest;
import org.hl7.fhir.dstu3.model.MedicationStatement;
import org.hl7.fhir.dstu3.model.Quantity;
import org.hl7.fhir.dstu3.model.Reference;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;
import org.junit.jupiter.api.Test;

import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The STU3 content fixes of docs/getrecord-fhir-r4.md step 4, for the inputs the golden files don't cover. Each of
 * these inputs threw, dropped data or produced invalid FHIR in the original builders.
 */
class Step4FixesTest {

    @Test
    void appointmentStatusTermsMapWithoutThrowing() {
        assertEquals(AppointmentStatus.FULFILLED, Appointment.status("Finished"));
        assertEquals(AppointmentStatus.FULFILLED, Appointment.status("Fulfilled"));
        assertEquals(AppointmentStatus.NOSHOW, Appointment.status("No Show"));
        assertEquals(AppointmentStatus.NOSHOW, Appointment.status("Did Not Attend"));
        assertEquals(AppointmentStatus.CANCELLED, Appointment.status("Cancelled by Patient"));
        assertEquals(AppointmentStatus.CANCELLED, Appointment.status("cancelled"));
        assertEquals(AppointmentStatus.ENTEREDINERROR, Appointment.status("Entered in Error"));
        assertEquals(AppointmentStatus.ARRIVED, Appointment.status("Waiting"));
        assertNull(Appointment.status("Patient Walked Out"));
        assertNull(Appointment.status(""));
    }

    @Test
    void anUnknownAppointmentStatusIsDataAbsentNotAGuess() throws Exception {
        var a = new org.hl7.fhir.dstu3.model.Appointment();
        Appointment.setStatus(a, "Patient Walked Out");
        assertNull(a.getStatus());
        Extension dar = a.getStatusElement().getExtensionByUrl(Appointment.DATA_ABSENT_REASON);
        assertNotNull(dar);
        assertEquals("unknown", ((CodeType) dar.getValue()).getValue());
        String json = FhirContext.forDstu3Cached().newJsonParser().encodeResourceToString(a);
        assertTrue(json.contains("\"_status\""), json);

        var r4 = (org.hl7.fhir.r4.model.Appointment) org.endeavourhealth.getFHIRRecordAPI.api.process.r4.R4Output.toR4(a).get(0);
        assertNull(r4.getStatus());
        assertNotNull(r4.getStatusElement().getExtensionByUrl(Appointment.DATA_ABSENT_REASON), "kept in R4");

        var none = new org.hl7.fhir.dstu3.model.Appointment();
        Appointment.setStatus(none, null);
        assertFalse(none.getStatusElement().hasExtension(), "no term: no status, as before");
    }

    @Test
    void everyContactTypeIsKept() {
        assertEquals(ContactPointSystem.PHONE, Patient.contactSystem("Phone"));
        assertEquals(ContactPointSystem.PHONE, Patient.contactSystem("Mobile telephone"));
        assertEquals(ContactPointSystem.EMAIL, Patient.contactSystem("Email"));
        assertEquals(ContactPointSystem.EMAIL, Patient.contactSystem("E-mail"));
        assertEquals(ContactPointSystem.FAX, Patient.contactSystem("Fax"));
        assertEquals(ContactPointSystem.OTHER, Patient.contactSystem("Carrier pigeon"));
        assertNull(Patient.contactSystem(""));
        assertNull(Patient.contactSystem(null));
    }

    @Test
    void ucumOnlyForKnownUnits() {
        Quantity known = new Quantity();
        Ucum.setUnit(known, "mmol/L");
        assertEquals(Ucum.SYSTEM, known.getSystem());
        assertEquals("mmol/L", known.getCode());

        Quantity mapped = new Quantity();
        Ucum.setUnit(mapped, "mmHg");
        assertEquals("mm[Hg]", mapped.getCode());
        assertEquals("mmHg", mapped.getUnit(), "the unit text stays as recorded");

        Quantity freeText = new Quantity();
        Ucum.setUnit(freeText, "puffs");
        assertEquals("puffs", freeText.getUnit());
        assertFalse(freeText.hasSystem() || freeText.hasCode(), "no UCUM claim for free text");
    }

    @Test
    void referenceRangeBoundsWithoutComparatorOrLowDontThrow() throws Exception {
        var dal = new GoldenStu3Test.FakeDal() {
            @Override
            public String getJsonValueFromObservationAdditional(Long id) {
                return "[{\"high\":{\"value\":6.0,\"unit\":\"mmol/L\"}}]";
            }
        };
        var obs = new Observation(observation(), dal).getObservationResource();
        assertEquals(1, obs.getReferenceRange().size());
        assertFalse(obs.getReferenceRangeFirstRep().hasLow());
        assertEquals(6.0, obs.getReferenceRangeFirstRep().getHigh().getValue().doubleValue());
        assertFalse(obs.getReferenceRangeFirstRep().getHigh().hasComparator());

        var noValue = new GoldenStu3Test.FakeDal() {
            @Override
            public String getJsonValueFromObservationAdditional(Long id) {
                return "[{\"low\":{\"comparator\":\">=\"}}]";
            }
        };
        assertTrue(new Observation(observation(), noValue).getObservationResource().getReferenceRange().isEmpty(),
                "no usable bound: no empty referenceRange");
    }

    @Test
    void aConditionWithoutStatusIsBuilt() throws Exception {
        var c = GoldenStu3Test.fill(new ConditionFull(), "id", 1L, "date", new Date(0), "clinicalStatus", null,
                "name", "Asthma", "code", "195967001", "codeURL", "http://snomed.info/sct");
        assertFalse(Condition.getConditionResource(c, new GoldenStu3Test.FakeDal()).hasClinicalStatus());
        assertFalse(VisitDiagnosis.getConditionResource(c, new GoldenStu3Test.FakeDal()).hasClinicalStatus());
    }

    @Test
    void palantirKeepsTheRequestsBasedOn() throws Exception {
        MedicationStatement statement = new MedicationStatement();
        statement.setId("s1");
        MedicationRequest request = new MedicationRequest();
        request.setId("r1");
        statement.addBasedOn(new Reference(request));
        Bundle bundle = new Bundle().setType(Bundle.BundleType.COLLECTION);
        bundle.addEntry().setResource(statement);
        bundle.addEntry().setResource(request);
        JSONObject json = (JSONObject) new JSONParser().parse(
                FhirContext.forDstu3Cached().newJsonParser().encodeResourceToString(bundle));

        Map<String, Object> out = PalantirBundleMapper.mapToFhirToPalantir(json, null, true);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> requests = (List<Map<String, Object>>) out.get("medicationRequests");
        assertEquals(List.of("MedicationStatement/s1"), requests.get(0).get("basedOn"));
    }

    private static ObservationFull observation() throws Exception {
        return GoldenStu3Test.fill(new ObservationFull(), "id", 9L, "patientId", 1L, "date", new Date(0),
                "dateStr", "2022-04-05 09:35:00", "description", "", "resultValue", 5.0, "resultValueUnits", "mmol/L",
                "code", "1022191000000100", "name", "Serum HbA1c level", "codeURL", "http://snomed.info/sct",
                "category", "x", "categoryCode", "laboratory", "categoryText", "Laboratory");
    }
}
