package org.endeavourhealth.getFHIRRecordAPI.api.resources;

import org.endeavourhealth.getFHIRRecordAPI.api.process.r4.R4Output;
import org.hl7.fhir.instance.model.api.IBaseResource;
import org.hl7.fhir.r4.model.Resource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Golden files for the FHIR R4 / UK Core output (docs/getrecord-fhir-r4.md step 3): every {@link GoldenStu3Test} case is
 * converted by {@link R4Output} and compared with {@code src/test/resources/golden/r4/<case>.json}, a JSON array of the
 * converted resource followed by any resource the UK Core adapter derived from it. {@code Bundle-sample} is a small
 * bundle wired the way {@code FhirApi} wires it (references made from in-memory resources), converted as a whole.
 *
 * <p>Same rules as the STU3 golden test: ids become {@code UUID-n}, today's timestamps {@code NOW}, canonical layout;
 * regenerate with {@code -Dgolden.update=true} and review the diff.</p>
 */
class GoldenR4Test {

    private static final Path GOLDEN = Path.of("src/test/resources/golden/r4");
    private static final boolean UPDATE = Boolean.getBoolean("golden.update");

    @BeforeAll
    static void fixZoneAndLocale() {
        GoldenStu3Test.fixZoneAndLocale();
    }

    @AfterAll
    static void restoreZoneAndLocale() {
        GoldenStu3Test.restoreZoneAndLocale();
    }

    /** every case's R4 resources (also used by UkCoreValidationTest) */
    static Map<String, List<Resource>> r4Cases() throws Exception {
        Map<String, List<Resource>> out = new LinkedHashMap<>();
        for (Map.Entry<String, Callable<IBaseResource>> e : GoldenStu3Test.cases().entrySet()) {
            out.put(e.getKey(), R4Output.toR4((org.hl7.fhir.dstu3.model.Resource) e.getValue().call()));
        }
        out.put("Bundle-sample", List.of(R4Output.toR4(sampleBundle())));
        return out;
    }

    /**
     * A bundle with one of each resource type, wired the way FhirApi wires them (references made from in-memory
     * resources): subjects / patients, the GP and the practice, medication references, list items.
     */
    static org.hl7.fhir.dstu3.model.Bundle sampleBundle() throws Exception {
        Map<String, Callable<IBaseResource>> c = GoldenStu3Test.cases();
        Map<String, org.hl7.fhir.dstu3.model.Resource> r = new LinkedHashMap<>();
        for (String name : List.of("Patient", "Organization", "Practitioner", "Location", "Condition-problem",
                "List-conditions", "AllergyIntolerance", "List-allergies", "Medication", "MedicationStatement-active",
                "MedicationRequest", "List-medication-statements", "Immunization", "Observation-quantity",
                "List-observations", "DiagnosticReport", "Encounter", "EpisodeOfCare", "Appointment", "Procedure",
                "FamilyMemberHistory", "ReferralRequest", "Flag")) {
            r.put(name, (org.hl7.fhir.dstu3.model.Resource) c.get(name).call());
        }
        var patient = (org.hl7.fhir.dstu3.model.Patient) r.get("Patient");
        var gp = r.get("Practitioner");
        var practice = r.get("Organization");
        java.util.function.Function<org.hl7.fhir.dstu3.model.Resource, org.hl7.fhir.dstu3.model.Reference> ref =
                org.hl7.fhir.dstu3.model.Reference::new;
        patient.setManagingOrganization(ref.apply(practice));
        patient.setGeneralPractitioner(List.of(ref.apply(gp)));

        var problem = (org.hl7.fhir.dstu3.model.Condition) r.get("Condition-problem");
        problem.setSubject(ref.apply(patient)).setAsserter(ref.apply(gp));
        var allergy = (org.hl7.fhir.dstu3.model.AllergyIntolerance) r.get("AllergyIntolerance");
        allergy.setPatient(ref.apply(patient)).setRecorder(ref.apply(gp));
        var statement = (org.hl7.fhir.dstu3.model.MedicationStatement) r.get("MedicationStatement-active");
        statement.setSubject(ref.apply(patient)).setInformationSource(ref.apply(gp)).setMedication(ref.apply(r.get("Medication")));
        var request = (org.hl7.fhir.dstu3.model.MedicationRequest) r.get("MedicationRequest");
        request.setSubject(ref.apply(patient)).setMedication(ref.apply(r.get("Medication")));
        statement.addBasedOn(ref.apply(request)); // as FhirApi since step 4 (was request.basedOn → statement)
        request.getRequester().setAgent(ref.apply(gp));
        var immunization = (org.hl7.fhir.dstu3.model.Immunization) r.get("Immunization");
        immunization.setPatient(ref.apply(patient));
        var observation = (org.hl7.fhir.dstu3.model.Observation) r.get("Observation-quantity");
        observation.setSubject(ref.apply(patient)).addPerformer(ref.apply(gp));
        var report = (org.hl7.fhir.dstu3.model.DiagnosticReport) r.get("DiagnosticReport");
        report.setSubject(ref.apply(patient)).addPerformer().setActor(ref.apply(gp));
        var encounter = (org.hl7.fhir.dstu3.model.Encounter) r.get("Encounter");
        encounter.setSubject(ref.apply(patient)).setServiceProvider(ref.apply(practice));
        encounter.addParticipant().setIndividual(ref.apply(gp));
        var episode = (org.hl7.fhir.dstu3.model.EpisodeOfCare) r.get("EpisodeOfCare");
        episode.setPatient(ref.apply(patient)).setManagingOrganization(ref.apply(practice)).setCareManager(ref.apply(gp));
        var appointment = (org.hl7.fhir.dstu3.model.Appointment) r.get("Appointment");
        appointment.addParticipant().setActor(ref.apply(patient))
                .setStatus(org.hl7.fhir.dstu3.model.Appointment.ParticipationStatus.ACCEPTED);
        appointment.addParticipant().setActor(ref.apply(gp))
                .setStatus(org.hl7.fhir.dstu3.model.Appointment.ParticipationStatus.ACCEPTED);
        var procedure = (org.hl7.fhir.dstu3.model.Procedure) r.get("Procedure");
        procedure.setSubject(ref.apply(patient)).addPerformer().setActor(ref.apply(gp));
        ((org.hl7.fhir.dstu3.model.FamilyMemberHistory) r.get("FamilyMemberHistory")).setPatient(ref.apply(patient));
        var referral = (org.hl7.fhir.dstu3.model.ReferralRequest) r.get("ReferralRequest");
        referral.setSubject(ref.apply(patient)).getRequester().setAgent(ref.apply(gp));
        referral.addRecipient(ref.apply(practice));
        ((org.hl7.fhir.dstu3.model.Flag) r.get("Flag")).setSubject(ref.apply(patient));

        String[][] lists = {{"List-conditions", "Condition-problem"}, {"List-allergies", "AllergyIntolerance"},
                {"List-medication-statements", "MedicationStatement-active"}, {"List-observations", "Observation-quantity"}};
        for (String[] l : lists) {
            var list = (org.hl7.fhir.dstu3.model.ListResource) r.get(l[0]);
            list.setSubject(ref.apply(patient));
            list.addEntry().setItem(ref.apply(r.get(l[1])));
        }

        var bundle = new org.hl7.fhir.dstu3.model.Bundle().setType(org.hl7.fhir.dstu3.model.Bundle.BundleType.COLLECTION);
        bundle.getMeta().addProfile("https://fhir.hl7.org.uk/STU3/StructureDefinition/CareConnect-StructuredRecord-Bundle-1");
        for (org.hl7.fhir.dstu3.model.Resource res : r.values()) {
            bundle.addEntry().setResource(res);
        }
        return bundle;
    }

    static String encode(List<Resource> resources) throws Exception {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < resources.size(); i++) {
            json.append(i == 0 ? "" : ",").append(R4Output.FHIR_R4.newJsonParser().encodeResourceToString(resources.get(i)));
        }
        return GoldenStu3Test.normalise(GoldenStu3Test.canonical(json.append("]").toString()));
    }

    @TestFactory
    List<DynamicTest> everyCaseMatchesItsR4GoldenFile() throws Exception {
        List<DynamicTest> tests = new ArrayList<>();
        for (Map.Entry<String, List<Resource>> e : r4Cases().entrySet()) {
            tests.add(DynamicTest.dynamicTest(e.getKey(), () -> {
                String actual = encode(e.getValue());
                Path file = GOLDEN.resolve(e.getKey() + ".json");
                if (UPDATE) {
                    Files.createDirectories(GOLDEN);
                    Files.writeString(file, actual, StandardCharsets.UTF_8);
                    return;
                }
                assertTrue(Files.exists(file), "no golden file " + file + ": run with -Dgolden.update=true and review it");
                String expected = Files.readString(file, StandardCharsets.UTF_8).replace("\r\n", "\n");
                assertEquals(expected, actual, "R4 output of " + e.getKey() + " changed (golden file " + file
                        + "). If intended, regenerate with -Dgolden.update=true and review the diff");
            }));
        }
        return tests;
    }

    @Test
    void noCareConnectOrRelativeUrlSurvives() throws Exception {
        for (Map.Entry<String, List<Resource>> e : r4Cases().entrySet()) {
            String json = encode(e.getValue());
            assertFalse(json.contains("CareConnect-") && json.contains("StructureDefinition/CareConnect"),
                    e.getKey() + " still has a CareConnect profile or extension");
            assertFalse(json.contains("UKCR-"), e.getKey() + " still has a UKCR extension");
            assertFalse(json.contains("\"url\" : \"descriptionDisplay\""), e.getKey() + " has a relative extension URL");
            assertFalse(json.contains("/STU3/StructureDefinition/"), e.getKey() + " has an STU3 StructureDefinition");
        }
    }

    @Test
    void theStu3BundleIsNotChangedByConversion() throws Exception {
        var stu3 = sampleBundle();
        var stu3Json = ca.uhn.fhir.context.FhirContext.forDstu3().newJsonParser();
        String before = stu3Json.encodeResourceToString(stu3);
        R4Output.toR4(stu3);
        assertEquals(before, stu3Json.encodeResourceToString(stu3));
    }

    @Test
    void everyR4GoldenFileHasACase() throws Exception {
        if (!Files.isDirectory(GOLDEN)) {
            return;
        }
        Set<String> names = r4Cases().keySet();
        try (var files = Files.list(GOLDEN)) {
            List<String> orphans = files.map(p -> p.getFileName().toString().replaceFirst("\\.json$", ""))
                    .filter(n -> !names.contains(n)).sorted().toList();
            assertTrue(orphans.isEmpty(), "R4 golden files without a case (remove them): " + orphans);
        }
    }
}
