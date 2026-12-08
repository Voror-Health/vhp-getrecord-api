package org.endeavourhealth.getFHIRRecordAPI.api.openehr.builders;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.endeavourhealth.getFHIRRecordAPI.api.process.OpenEhrApi;
import org.endeavourhealth.getFHIRRecordAPI.common.models.*;
import org.endeavourhealth.getFHIRRecordAPI.common.models.openehr.*;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.Date;

import static org.junit.Assert.*;

public class BuildersTest {

    private static final Gson GSON = new GsonBuilder()
            .excludeFieldsWithoutExposeAnnotation()
            .create();

    // --- DvTypeBuilder tests ---

    @Test
    public void testDvTypeBuilderText() {
        RmDvText text = DvTypeBuilder.text("hello");
        assertNotNull(text);
        assertEquals("DV_TEXT", text._type);
        assertEquals("hello", text.value);
    }

    @Test
    public void testDvTypeBuilderTextNull() {
        RmDvText text = DvTypeBuilder.text(null);
        assertNotNull(text);
        assertEquals("Not specified", text.value);
    }

    @Test
    public void testDvTypeBuilderCodedText() {
        RmDvCodedText ct = DvTypeBuilder.codedText("Systolic BP", "271649006");
        assertNotNull(ct);
        assertEquals("DV_CODED_TEXT", ct._type);
        assertEquals("Systolic BP", ct.value);
        assertNotNull(ct.definingCode);
        assertEquals("Unknown Ontology", ct.definingCode.valueSet);
        assertEquals("271649006", ct.definingCode.symbol);
    }

    @Test
    public void testCodeSystemToValueSet() {
        assertEquals("SNOMED-CT", DvTypeBuilder.codeSystemToValueSet("http://snomed.info/sct"));
        assertEquals("Read2", DvTypeBuilder.codeSystemToValueSet("http://read.info/readv2"));
        assertEquals("Read3", DvTypeBuilder.codeSystemToValueSet("http://read.info/ctv3"));
        assertEquals("EMIS Local", DvTypeBuilder.codeSystemToValueSet("http://emis.info/emis_local"));
        assertEquals("OPCS-4", DvTypeBuilder.codeSystemToValueSet("http://opcs.info/opcs4"));
        assertEquals("ICD-10", DvTypeBuilder.codeSystemToValueSet("http://icd10.info/icd10"));
        assertEquals("TPP Local", DvTypeBuilder.codeSystemToValueSet("http://tpp.info/tpp_local"));
        assertEquals("Barts Cerner", DvTypeBuilder.codeSystemToValueSet("http://barts.info/barts_cerner"));
        assertEquals("Unknown Ontology", DvTypeBuilder.codeSystemToValueSet(null));
        assertEquals("Unknown Ontology", DvTypeBuilder.codeSystemToValueSet(""));
        assertEquals("Unknown Ontology", DvTypeBuilder.codeSystemToValueSet("http://unknown.info/system"));
    }

    @Test
    public void testDvTypeBuilderCodedTextCustomValueSet() {
        RmDvCodedText ct = DvTypeBuilder.codedText("Event", "event", "openehr");
        assertNotNull(ct);
        assertEquals("openehr", ct.definingCode.valueSet);
    }

    @Test
    public void testDvTypeBuilderQuantity() {
        RmDvQuantity qty = DvTypeBuilder.quantity(120.0, "mmHg");
        assertNotNull(qty);
        assertEquals("DV_QUANTITY", qty._type);
        assertEquals(120.0, qty.magnitude, 0.001);
        assertEquals("mmHg", qty.units);
    }

    @Test
    public void testDvTypeBuilderQuantityNull() {
        assertNull(DvTypeBuilder.quantity(null, "mmHg"));
    }

    @Test
    public void testDvTypeBuilderDateTimeWithDate() {
        RmDvDateTime dt = DvTypeBuilder.dateTime(new Date());
        assertNotNull(dt);
        assertEquals("DV_DATE_TIME", dt._type);
        assertNotNull(dt.value);
        assertTrue(dt.value.contains("T"));
    }

    @Test
    public void testDvTypeBuilderDateTimeWithString() {
        RmDvDateTime dt = DvTypeBuilder.dateTime("01-Jun-2024");
        assertNotNull(dt);
        assertEquals("DV_DATE_TIME", dt._type);
        assertTrue(dt.value.contains("2024"));
    }

    @Test
    public void testDvTypeBuilderBooleanVal() {
        RmDvBoolean b = DvTypeBuilder.booleanVal(true);
        assertNotNull(b);
        assertEquals("DV_BOOLEAN", b._type);
        assertTrue(b.value);
    }

    @Test
    public void testDvTypeBuilderBooleanValInt() {
        RmDvBoolean b = DvTypeBuilder.booleanVal(1);
        assertNotNull(b);
        assertTrue(b.value);
        RmDvBoolean b0 = DvTypeBuilder.booleanVal(0);
        assertFalse(b0.value);
    }

    @Test
    public void testDvTypeBuilderIdentifier() {
        RmDvIdentifier id = DvTypeBuilder.identifier("12345", "external", "compassV2");
        assertNotNull(id);
        assertEquals("DV_IDENTIFIER", id._type);
        assertEquals("12345", id.identifier);
        assertEquals("external", id.type);
        assertEquals("compassV2", id.issuer);
    }

    @Test
    public void testDvTypeBuilderLanguage() {
        RmDvCodedText lang = DvTypeBuilder.language();
        assertNotNull(lang);
        assertEquals("en", lang.value);
        assertEquals("IANA subtag-registry", lang.definingCode.valueSet);
    }

    @Test
    public void testDvTypeBuilderEncoding() {
        RmDvCodedText enc = DvTypeBuilder.encoding();
        assertNotNull(enc);
        assertEquals("UTF-8", enc.value);
    }

    @Test
    public void testDvTypeBuilderPartySelf() {
        RmPartySelf self = DvTypeBuilder.partySelf();
        assertNotNull(self);
        assertEquals("PARTY_SELF", self._type);
    }

    @Test
    public void testDvTypeBuilderPartyIdentified() {
        RmPartyIdentified p = DvTypeBuilder.partyIdentified("Dr Smith", "12345");
        assertNotNull(p);
        assertEquals("PARTY_IDENTIFIED", p._type);
        assertEquals("Dr Smith", p.name);
        assertNotNull(p.externalRef);
        assertEquals("12345", p.externalRef.identifier);
    }

    // --- ObservationBuilder tests ---

    @Test
    public void testObservationBuilder() throws Exception {
        ObservationFull model = new ObservationFull();
        setField(model, "id", 12345L);
        setField(model, "name", "Systolic blood pressure");
        setField(model, "code", "271649006");
        setField(model, "codeURL", "http://snomed.info/sct");
        setField(model, "resultValue", 120.0);
        setField(model, "resultValueUnits", "mmHg");
        setField(model, "category", "vital-signs");
        setField(model, "date", new Date());
        setField(model, "practitionerId", 999L);
        setField(model, "encounterId", 100L);

        RmObservation obs = ObservationBuilder.build(model);
        assertEquals("OBSERVATION", obs._type);
        assertNotNull(obs.name);
        assertEquals("271649006", obs.name.definingCode.symbol);
        assertNotNull(obs.data);
        assertNotNull(obs.data.events);
        assertEquals(1, obs.data.events.size());

        String json = GSON.toJson(obs);
        assertTrue(json.contains("\"_type\":\"OBSERVATION\""));
        assertTrue(json.contains("\"magnitude\":120.0"));
        assertTrue(json.contains("\"units\":\"mmHg\""));
    }

    // --- ConditionBuilder tests ---

    @Test
    public void testConditionBuilder() throws Exception {
        ConditionFull model = new ConditionFull();
        setField(model, "name", "Hypertension");
        setField(model, "code", "38341003");
        setField(model, "clinicalStatus", "active");
        setField(model, "date", new Date());

        RmEvaluation eval = ConditionBuilder.build(model);
        assertEquals("EVALUATION", eval._type);
        assertNotNull(eval.name);
        assertEquals("38341003", eval.name.definingCode.symbol);
        assertNotNull(eval.data);

        String json = GSON.toJson(eval);
        assertTrue(json.contains("\"_type\":\"EVALUATION\""));
        assertTrue(json.contains("Hypertension"));
    }

    // --- AllergyBuilder tests ---

    @Test
    public void testAllergyBuilder() throws Exception {
        AllergyFull model = new AllergyFull();
        setField(model, "name", "Penicillin");
        setField(model, "code", "7980");
        setField(model, "status", "active");
        setField(model, "date", new Date());

        RmEvaluation eval = AllergyBuilder.build(model);
        assertEquals("EVALUATION", eval._type);
        assertNotNull(eval.name);
        assertEquals("7980", eval.name.definingCode.symbol);

        String json = GSON.toJson(eval);
        assertTrue(json.contains("\"_type\":\"EVALUATION\""));
        assertTrue(json.contains("Penicillin"));
    }

    // --- ActionBuilder tests ---

    @Test
    public void testActionBuilder() throws Exception {
        MedicationStatementFull model = new MedicationStatementFull();
        setField(model, "id", 555L);
        setField(model, "name", "Aspirin");
        setField(model, "code", "1191");
        setField(model, "dose", "75mg daily");
        setField(model, "date", "01-Jun-2024");
        setField(model, "practitionerId", 100L);

        RmAction action = ActionBuilder.build(model);
        assertEquals("ACTION", action._type);
        assertNotNull(action.name);
        assertEquals("1191", action.name.definingCode.symbol);
        assertNotNull(action.description);
        assertNotNull(action.ismTransition);
        assertEquals("complete", action.ismTransition.currentState.value);

        String json = GSON.toJson(action);
        assertTrue(json.contains("\"_type\":\"ACTION\""));
        assertTrue(json.contains("Aspirin"));
        assertTrue(json.contains("75mg daily"));
    }

    @Test
    public void testActionBuilderDiscontinue() throws Exception {
        MedicationStatementFull model = new MedicationStatementFull();
        setField(model, "id", 556L);
        setField(model, "name", "Ibuprofen");
        setField(model, "code", "3729");
        setField(model, "date", "01-Jun-2024");
        setField(model, "cancellationDate", "15-Jun-2024");

        RmAction action = ActionBuilder.build(model);
        assertEquals("discontinue", action.ismTransition.currentState.value);
        assertEquals("Medication cancelled", action.ismTransition.reason);
    }

    // --- ProcedureBuilder tests ---

    @Test
    public void testProcedureBuilder() throws Exception {
        ProcedureFull model = new ProcedureFull();
        setField(model, "name", "Appendectomy");
        setField(model, "code", "80146002");
        setField(model, "date", new Date());

        RmAction action = ProcedureBuilder.build(model);
        assertEquals("ACTION", action._type);
        assertNotNull(action.name);
        assertEquals("80146002", action.name.definingCode.symbol);
        assertEquals("complete", action.ismTransition.currentState.value);
    }

    // --- ImmunizationBuilder tests ---

    @Test
    public void testImmunizationBuilder() throws Exception {
        ImmunizationFull model = new ImmunizationFull();
        setField(model, "id", 777L);
        setField(model, "name", "COVID-19 Vaccine");
        setField(model, "code", "1234");
        setField(model, "clinicalEffectiveDate", new Date());

        RmAction action = ImmunizationBuilder.build(model);
        assertEquals("ACTION", action._type);
        assertNotNull(action.name);
        assertEquals("complete", action.ismTransition.currentState.value);
    }

    // --- ReferralBuilder tests ---

    @Test
    public void testReferralBuilder() throws Exception {
        ReferralRequestFull model = new ReferralRequestFull();
        setField(model, "typeDisplay", "Cardiology Referral");
        setField(model, "typeCode", "276201003");
        setField(model, "clinicalEffectiveDate", new Date());
        setField(model, "priority", "urgent");
        setField(model, "specialityName", "Cardiology");
        setField(model, "specialityCode", "394814009");

        RmAction action = ReferralBuilder.build(model);
        assertEquals("ACTION", action._type);
        assertNotNull(action.name);
        assertEquals("276201003", action.name.definingCode.symbol);
        assertNotNull(action.ismTransition);
    }

    // --- FamilyHistoryBuilder tests ---

    @Test
    public void testFamilyHistoryBuilder() throws Exception {
        FamilyMemberHistoryFull model = new FamilyMemberHistoryFull();
        setField(model, "name", "Heart Disease");
        setField(model, "code", "84229001");
        setField(model, "date", "01-Jun-2024");

        RmObservation obs = FamilyHistoryBuilder.build(model);
        assertEquals("OBSERVATION", obs._type);
        assertNotNull(obs.name);
        assertEquals("84229001", obs.name.definingCode.symbol);
        assertNotNull(obs.data);
    }

    // --- AlertBuilder tests ---

    @Test
    public void testAlertBuilder() throws Exception {
        AlertFull model = new AlertFull();
        setField(model, "flag_text", "Penicillin allergy");
        setField(model, "is_active", 1);

        RmCluster cluster = AlertBuilder.build(model);
        assertEquals("CLUSTER", cluster._type);
        assertNotNull(cluster.items);
        assertEquals(2, cluster.items.size());
    }

    // --- Helper ---

    private static void setField(Object obj, String fieldName, Object value) throws Exception {
        Field field = null;
        Class<?> clazz = obj.getClass();
        while (clazz != null) {
            try {
                field = clazz.getDeclaredField(fieldName);
                break;
            } catch (NoSuchFieldException e) {
                clazz = clazz.getSuperclass();
            }
        }
        if (field == null) throw new NoSuchFieldException(fieldName);
        field.setAccessible(true);
        field.set(obj, value);
    }
}
