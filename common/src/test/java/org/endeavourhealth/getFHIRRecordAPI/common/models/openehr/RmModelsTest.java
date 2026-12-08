package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.junit.Test;
import static org.junit.Assert.*;

public class RmModelsTest {

    private static final Gson GSON = new GsonBuilder()
            .excludeFieldsWithoutExposeAnnotation()
            .create();

    @Test
    public void testRmCompositionSerialization() throws Exception {
        RmComposition comp = new RmComposition();
        comp.uid = new RmHierObjectId("test-uuid-123");
        comp.name = new RmDvCodedText();
        comp.name.value = "Test Composition";

        String json = GSON.toJson(comp);
        assertTrue(json.contains("\"_type\":\"COMPOSITION\""));
        assertTrue(json.contains("\"uid\""));
        assertTrue(json.contains("test-uuid-123"));
        assertTrue(json.contains("Test Composition"));
    }

    @Test
    public void testRmObservationSerialization() throws Exception {
        RmObservation obs = new RmObservation();
        obs.archetypeNodeId = "observation_vital_signs";
        obs.name = new RmDvCodedText();
        obs.name.value = "Blood pressure";
        obs.name.definingCode = new RmDvCodedText.DefiningCode("SNOMED-CT", "36405001");
        obs.language = new RmDvCodedText();
        obs.language.value = "en";
        obs.encoding = new RmDvCodedText();
        obs.encoding.value = "UTF-8";
        obs.subject = new RmPartySelf();
        obs.data = new RmHistory();
        obs.data.origin = new RmDvDateTime("2024-06-01T10:00:00+00:00");
        obs.data.events = java.util.Arrays.asList(new RmPointEvent());

        String json = GSON.toJson(obs);
        assertTrue(json.contains("\"_type\":\"OBSERVATION\""));
        assertTrue(json.contains("\"archetype_node_id\":\"observation_vital_signs\""));
        assertTrue(json.contains("Blood pressure"));
        assertTrue(json.contains("36405001"));
    }

    @Test
    public void testRmActionSerialization() throws Exception {
        RmAction action = new RmAction();
        action.archetypeNodeId = "medication";
        action.name = new RmDvCodedText();
        action.name.value = "Aspirin";
        action.time = new RmDvDateTime("2024-06-01T10:00:00+00:00");
        action.ismTransition = new RmIsmTransition();
        action.ismTransition.currentState = new RmDvCodedText();
        action.ismTransition.currentState.value = "complete";

        String json = GSON.toJson(action);
        assertTrue(json.contains("\"_type\":\"ACTION\""));
        assertTrue(json.contains("\"ism_transition\""));
        assertTrue(json.contains("Aspirin"));
        assertTrue(json.contains("complete"));
    }

    @Test
    public void testRmEvaluationSerialization() throws Exception {
        RmEvaluation eval = new RmEvaluation();
        eval.archetypeNodeId = "condition";
        eval.name = new RmDvCodedText();
        eval.name.value = "Hypertension";
        eval.time = new RmDvDateTime("2024-06-01T10:00:00+00:00");
        eval.data = new RmItemTree();

        String json = GSON.toJson(eval);
        assertTrue(json.contains("\"_type\":\"EVALUATION\""));
        assertTrue(json.contains("Hypertension"));
    }

    @Test
    public void testRmClusterSerialization() throws Exception {
        RmCluster cluster = new RmCluster();
        cluster.archetypeNodeId = "alert";
        cluster.name = new RmDvText("Alert");
        cluster.items = java.util.Arrays.asList(new RmElement());

        String json = GSON.toJson(cluster);
        assertTrue(json.contains("\"_type\":\"CLUSTER\""));
        assertTrue(json.contains("Alert"));
    }

    @Test
    public void testRmDvCodedTextSerialization() throws Exception {
        RmDvCodedText ct = new RmDvCodedText();
        ct.value = "Systolic blood pressure";
        ct.definingCode = new RmDvCodedText.DefiningCode("SNOMED-CT", "271649006");

        String json = GSON.toJson(ct);
        assertTrue(json.contains("\"_type\":\"DV_CODED_TEXT\""));
        assertTrue(json.contains("\"value_set\":\"SNOMED-CT\""));
        assertTrue(json.contains("\"symbol\":\"271649006\""));
    }

    @Test
    public void testRmDvQuantitySerialization() throws Exception {
        RmDvQuantity qty = new RmDvQuantity(120.0, "mmHg");

        String json = GSON.toJson(qty);
        assertTrue(json.contains("\"_type\":\"DV_QUANTITY\""));
        assertTrue(json.contains("\"magnitude\":120.0"));
        assertTrue(json.contains("\"units\":\"mmHg\""));
    }

    @Test
    public void testRmDvDateTimeSerialization() throws Exception {
        RmDvDateTime dt = new RmDvDateTime("2024-06-01T10:30:00+00:00");

        String json = GSON.toJson(dt);
        assertTrue(json.contains("\"_type\":\"DV_DATE_TIME\""));
        assertTrue(json.contains("2024-06-01T10:30:00+00:00"));
    }

    @Test
    public void testRmDvBooleanSerialization() throws Exception {
        RmDvBoolean b = new RmDvBoolean(true);

        String json = GSON.toJson(b);
        assertTrue(json.contains("\"_type\":\"DV_BOOLEAN\""));
        assertTrue(json.contains("\"value\":true"));
    }

    @Test
    public void testRmPartySelfSerialization() throws Exception {
        RmPartySelf self = new RmPartySelf();

        String json = GSON.toJson(self);
        assertTrue(json.contains("\"_type\":\"PARTY_SELF\""));
    }

    @Test
    public void testRmPartyIdentifiedSerialization() throws Exception {
        RmPartyIdentified party = new RmPartyIdentified();
        party.name = "Practitioner-12345";

        String json = GSON.toJson(party);
        assertTrue(json.contains("\"_type\":\"PARTY_IDENTIFIED\""));
        assertTrue(json.contains("Practitioner-12345"));
    }

    @Test
    public void testRmHierObjectIdSerialization() throws Exception {
        RmHierObjectId uid = new RmHierObjectId("abc-123-def");

        String json = GSON.toJson(uid);
        assertTrue(json.contains("\"_type\":\"HIER_OBJECT_ID\""));
        assertTrue(json.contains("abc-123-def"));
    }

    @Test
    public void testRmArchetypeDetailsSerialization() throws Exception {
        RmArchetypeDetails details = new RmArchetypeDetails();
        details.archetypeId = new RmArchetypeDetails.ArchetypeId("openEHR-EHR_COMPOSITION.clinical_encounter.v1");

        String json = GSON.toJson(details);
        assertTrue(json.contains("\"_type\":\"ARCHETYPE_DETAILS\""));
        assertTrue(json.contains("\"rm_version\":\"1.1.0\""));
        assertTrue(json.contains("openEHR-EHR_COMPOSITION.clinical_encounter.v1"));
    }

    @Test
    public void testRmElementSerialization() throws Exception {
        RmElement element = new RmElement();
        element.archetypeNodeId = "at0001";
        element.name = new RmDvText("Test Element");
        element.value = new RmDvCodedText();
        ((RmDvCodedText) element.value).value = "Test Value";

        String json = GSON.toJson(element);
        assertTrue(json.contains("\"_type\":\"ELEMENT\""));
        assertTrue(json.contains("at0001"));
        assertTrue(json.contains("Test Element"));
    }

    @Test
    public void testRmItemTreeSerialization() throws Exception {
        RmItemTree tree = new RmItemTree();
        tree.archetypeNodeId = "items";
        tree.items = java.util.Arrays.asList(new RmElement());

        String json = GSON.toJson(tree);
        assertTrue(json.contains("\"_type\":\"ITEM_TREE\""));
        assertTrue(json.contains("\"archetype_node_id\":\"items\""));
    }

    @Test
    public void testRmHistorySerialization() throws Exception {
        RmHistory history = new RmHistory();
        history.origin = new RmDvDateTime("2024-06-01T10:00:00+00:00");
        history.events = java.util.Arrays.asList(new RmPointEvent());

        String json = GSON.toJson(history);
        assertTrue(json.contains("\"_type\":\"HISTORY\""));
        assertTrue(json.contains("2024-06-01T10:00:00+00:00"));
    }

    @Test
    public void testRmPointEventSerialization() throws Exception {
        RmPointEvent event = new RmPointEvent();
        event.archetypeNodeId = "at0040";
        event.time = new RmDvDateTime("2024-06-01T10:00:00+00:00");
        event.data = new RmItemTree();

        String json = GSON.toJson(event);
        assertTrue(json.contains("\"_type\":\"POINT_EVENT\""));
        assertTrue(json.contains("at0040"));
    }

    @Test
    public void testRmEventContextSerialization() throws Exception {
        RmEventContext ctx = new RmEventContext();
        ctx.startTime = new RmDvDateTime("2024-06-01T10:00:00+00:00");
        ctx.setting = new RmDvCodedText();
        ctx.setting.value = "general_practice";

        String json = GSON.toJson(ctx);
        assertTrue(json.contains("\"_type\":\"EVENT_CONTEXT\""));
        assertTrue(json.contains("\"start_time\""));
        assertTrue(json.contains("general_practice"));
    }

    @Test
    public void testRmIsmTransitionSerialization() throws Exception {
        RmIsmTransition trans = new RmIsmTransition();
        trans.currentState = new RmDvCodedText();
        trans.currentState.value = "complete";
        trans.actionUid = new RmDvIdentifier();
        trans.actionUid.identifier = "12345";

        String json = GSON.toJson(trans);
        assertTrue(json.contains("\"_type\":\"ISM_TRANSITION\""));
        assertTrue(json.contains("\"current_state\""));
        assertTrue(json.contains("complete"));
        assertTrue(json.contains("12345"));
    }

    @Test
    public void testRmDvIdentifierSerialization() throws Exception {
        RmDvIdentifier ident = new RmDvIdentifier();
        ident.identifier = "9999999999";
        ident.type = "nhs_number";
        ident.issuer = "NHS";

        String json = GSON.toJson(ident);
        assertTrue(json.contains("\"_type\":\"DV_IDENTIFIER\""));
        assertTrue(json.contains("9999999999"));
        assertTrue(json.contains("nhs_number"));
    }

    @Test
    public void testRmDvOrdinalSerialization() throws Exception {
        RmDvOrdinal ord = new RmDvOrdinal();
        ord.value = "1";
        ord.definingCode = new RmDvCodedText.DefiningCode("openehr", "at0006");

        String json = GSON.toJson(ord);
        assertTrue(json.contains("\"_type\":\"DV_ORDINAL\""));
        assertTrue(json.contains("1"));
    }
}
