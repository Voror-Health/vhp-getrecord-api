package org.endeavourhealth.getFHIRRecordAPI.api.resources;

import ca.uhn.fhir.context.FhirContext;
import org.endeavourhealth.getFHIRRecordAPI.common.dal.JDBCDAL;
import org.endeavourhealth.getFHIRRecordAPI.common.models.*;
import org.hl7.fhir.instance.model.api.IBaseResource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Golden-file tests for the FHIR STU3 output (step 1 of {@code docs/getrecord-fhir-r4.md}, 2026-12-08).
 *
 * <p>Every builder in {@code api/resources} is run on fixed model objects and its resource is encoded as HAPI's STU3
 * JSON. The result must match {@code src/test/resources/golden/stu3/<case>.json}. The point is to make any change to the
 * output visible: the HAPI 3.8 → 8.x upgrade (step 2) and later fixes must either leave these files unchanged or change
 * them on purpose, in the same change, so the difference can be reviewed.</p>
 *
 * <p>Random resource ids (the builders use {@code UUID.randomUUID()}) are replaced by {@code UUID-1}, {@code UUID-2}...
 * in order of first appearance. The JSON is compared in a canonical layout (Jackson's pretty printer, HAPI's key
 * order kept), so a change in HAPI's own pretty-printing (HAPI 8 puts short arrays on one line) is not a difference;
 * callers never see HAPI's layout anyway, because JSON responses are re-serialised compactly. The List builders stamp the current time: any dateTime on today's (or yesterday's,
 * for a run across midnight) date becomes {@code NOW}; every fixture date is in the past, so nothing real is hidden.
 * Timezone and locale are fixed to Europe/London and UK, because the builders format {@code Date}s with the JVM
 * defaults.</p>
 *
 * <p>To regenerate after an intended change: {@code mvn -pl API test -Dtest=GoldenStu3Test -Dgolden.update=true}, then
 * review the diff of {@code src/test/resources/golden/} before keeping it.</p>
 *
 * <p>Not covered: {@code FhirApi}'s bundle assembly (it needs the compassV2 database), and resources built only inside
 * {@code FhirApi}.</p>
 */
class GoldenStu3Test {

    private static final FhirContext FHIR = FhirContext.forDstu3();
    private static final Path GOLDEN = Path.of("src/test/resources/golden/stu3");
    private static final boolean UPDATE = Boolean.getBoolean("golden.update");
    private static final Pattern UUID_PATTERN =
            Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private static TimeZone savedZone;
    private static Locale savedLocale;

    @BeforeAll
    static void fixZoneAndLocale() {
        savedZone = TimeZone.getDefault();
        savedLocale = Locale.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"));
        Locale.setDefault(Locale.UK);
    }

    @AfterAll
    static void restoreZoneAndLocale() {
        TimeZone.setDefault(savedZone);
        Locale.setDefault(savedLocale);
    }

    // ------------------------------------------------------------------ the cases

    static Map<String, Callable<IBaseResource>> cases() {
        Map<String, Callable<IBaseResource>> c = new LinkedHashMap<>();
        FakeDal dal = new FakeDal();

        c.put("Patient", () -> Patient.getPatientResource(patient(), dal));
        c.put("Organization", () -> Organization.getOrganizationResource(fill(new OrganizationFull(),
                "id", 7001L, "odsCode", "F84001", "name", "Riverside Medical Centre", "postCode", "E1 6AN")));
        c.put("Practitioner", () -> Practitioner.getPractitionerResource(practitioner()));
        c.put("Practitioner-consultant", () -> Practitioner.getPractitionerResource("Dr Amina Shah"));
        c.put("PractitionerRole", () -> PractitionerRole.getPractitionerRoleResource(practitioner()));
        c.put("Location", () -> Location.getLocationResource(fill(new LocationFull(),
                "id", 7101L, "code", "F84001-01", "name", "Riverside Branch Surgery", "desc", "Branch surgery",
                "postCode", "E1 7AA")));

        c.put("Condition-problem", () -> Condition.getConditionResource(condition(true), dal));
        c.put("Condition-visit-diagnosis", () -> VisitDiagnosis.getConditionResource(condition(false), dal));
        c.put("List-conditions", ConditionList::getConditionListResource);
        c.put("List-visit-diagnoses", VisitDiagnosisList::getConditionListResource);
        c.put("List-allergies", AllergyList::getAllergyListResource);
        c.put("List-medication-statements", MedicationStatementList::getMedicationStatementListResource);
        c.put("List-observations", ObservationList::getObservationResource);

        c.put("AllergyIntolerance", () -> AllergyIntolerance.getAllergyIntoleranceResource(fill(new AllergyFull(),
                "id", 3001L, "patientId", 1001L, "date", date("2015-06-01"), "assertedDate", date("2015-06-02"),
                "status", "Active", "codeURL", "http://snomed.info/sct", "name", "Allergy to penicillin",
                "organizationId", 7001L, "practitionerId", 5001L, "code", "91936005")));

        c.put("MedicationStatement-active", () -> MedicationStatement.getMedicationStatementResource(medicationStatement("")));
        c.put("MedicationStatement-cancelled", () -> MedicationStatement.getMedicationStatementResource(medicationStatement("2020-03-01")));
        c.put("MedicationRequest", () -> MedicationStatement.getMedicationRequestResource(fill(new MedicationOrderFull(),
                "id", 4101L, "nhsNumber", "9434765919", "date", "2019-02-01", "dose", "One tablet twice a day",
                "qValue", 56.0, "qUnit", "tablet", "practitionerId", 5001L, "orgId", 7001L, "encounterId", 6001L,
                "durationDays", 28, "bnfReference", "0601022B0"), "active"));
        c.put("Medication", () -> MedicationStatement.getMedicationResource(medicationStatement("")));

        c.put("Immunization", () -> Immunization.getImmunizationResource(fill(new ImmunizationFull(),
                "id", 3101L, "clinicalEffectiveDate", date("2021-10-12"), "name", "Influenza vaccination",
                "codeURL", "http://snomed.info/sct", "code", "86198006", "encounterID", "6001",
                "practitionerID", "5001", "patientId", 1001L)));

        c.put("Observation-quantity", () -> new Observation(observation(true), dal).getObservationResource());
        c.put("Observation-text", () -> new Observation(observation(false), dal).getObservationResource());
        c.put("DiagnosticReport", () -> DiagnosticReport.getDiagnosticReportResource(fill(new DiagnosticReportFull(),
                "id", 3201L, "patientId", 1001L, "date", "2022-04-05", "description", "Full blood count",
                "resultValue", 0.0, "resultValueUnits", "", "code", "26604007", "name", "Full blood count",
                "codeURL", "http://snomed.info/sct", "organizationId", 7001L, "practitionerId", 5001L,
                "encounterId", 6001L, "category", "Haematology")));

        c.put("Encounter", () -> Encounter.getEncounterResource(fill(new EncounterFull(),
                "status", "finished", "name", "GP surgery consultation", "code", "185317003", "encounterid", 6001L,
                "patientId", 1001L, "date", "2022-04-05 09:30:00", "endDate", "2022-04-05 09:45:00",
                "episode_of_care_id", "8001", "practitionerId", 5001L, "organizationId", 7001L,
                "sp_organizationId", 7001L, "refConsultant", "", "codeURL", "http://snomed.info/sct",
                "specialityMap", speciality()), "GP"));
        c.put("EpisodeOfCare", () -> EpisodeOfCare.getEpisodeOfCareResource(List.of(fill(new EpisodeOfCareFull(),
                "id", 8001L, "patientId", 1001L, "code", "R", "name", "Regular", "dateRegistered", "2010-01-15",
                "dateRegisteredEnd", "", "organizationId", 7001L, "practitionerId", 5001L))));
        c.put("Appointment", () -> Appointment.getAppointmentResource(fill(new AppointmentFull(),
                "id", 3301L, "patientId", 1001L, "scheduleId", 9001L, "sp_organizationId", 7001L, "orgId", 7001L,
                "practitionerId", 5001L, "actualDuration", 12, "startDate", "2022-05-10 14:20:00",
                "plannedDuration", 10, "type", "Routine",
                // the concept description; "Finished" isn't a FHIR code and threw in the original (fixed in step 4:
                // mapped to fulfilled, unknown terms → data-absent-reason, Step4FixesTest)
                "status", "Finished", "refConsultant", "", "specialityMap", speciality())));
        c.put("Procedure", () -> Procedure.getProcedureResource(fill(new ProcedureFull(),
                "id", "3401", "patientId", 1001L, "date", date("2018-09-20"), "status", "completed",
                "name", "Excision of skin lesion", "code", "177302008", "codeURL", "http://snomed.info/sct",
                "practitionerId", 5001L, "organizationId", 7001L)));
        c.put("FamilyMemberHistory", () -> FamilyMemberHistory.getFamilyMemberHistoryResource(fill(new FamilyMemberHistoryFull(),
                "id", 3501L, "patientId", 1001L, "date", "2016-11-03", "organizationId", "7001",
                // the DAL's CASE WHEN ... THEN 'Active' ELSE 'Past'
                "status", "Active",
                "name", "Family history of diabetes mellitus", "code", "160303001", "practitionerId", 5001L,
                "codeURL", "http://snomed.info/sct")));
        c.put("ReferralRequest", () -> ReferralRequest.getReferralRequestResource(fill(new ReferralRequestFull(),
                "id", "3601", "patientId", 1001L, "practitionerId", "5001", "orgId", "7001",
                "recipientOrganizationId", "7201", "intent", "order", "clinicalEffectiveDate", date("2022-06-01"),
                "typeCode", "3457005", "typeDisplay", "Patient referral", "specialityCode", "394579002",
                "specialityName", "Cardiology", "endDate", "", "specialityCodeURL", "http://snomed.info/sct",
                "codeURL", "http://snomed.info/sct")));
        c.put("Flag", () -> Alert.getAlertResource(fill(new AlertFull(),
                "id", 3701L, "organization_id", "7001", "effective_date", "2019-01-08", "is_active", 1,
                "patient_id", 1001L, "flag_text", "Hard of hearing: face the patient when speaking")));
        return c;
    }

    // ------------------------------------------------------------------ fixtures

    private static PatientFull patient() throws Exception {
        // description1 is the contact type (Phone, Email...; the original dropped all but Phone, fixed in step 4),
        // description2 the use (Mobile/Work/Temporary/Old, otherwise home)
        TelecomFull phone = fill(new TelecomFull(), "id", "1001", "value", "07700 900123", "description1", "Phone",
                "description2", "Mobile");
        TelecomFull work = fill(new TelecomFull(), "id", "1001", "value", "020 7946 0000", "description1", "Phone",
                "description2", "Work");
        TelecomFull email = fill(new TelecomFull(), "id", "1001", "value", "test.patient@example.com",
                "description1", "Email", "description2", "Home");
        return fill(new PatientFull(),
                "id", "1001", "nhsNumber", "9434765919", "gender", "female", "lastname", "TESTPATIENT",
                "title", "Ms", "firstname", "ALEX", "dob", "14-Dec-1950", "dod", "", "adduse", "home",
                "add1", "1 Test Street", "add2", "Flat 2", "add3", "", "add4", "", "postcode", "E1 6AN",
                "city", "London", "otheraddresses", "", "orglocation", "F84001", "orgname", "Riverside Medical Centre",
                "startdate", "15-Jan-2010", "ethnicDescription", "White British", "practitionerId", 5001L,
                "registrationType", "Regular", "registrationStatusValue", "Fully Registered",
                "registrationEndDate", "", "telecomFullList", new ArrayList<>(List.of(phone, work, email)));
    }

    /** the DAL always sets a map (empty when nothing is found); keys code / value */
    private static Map<String, String> speciality() {
        Map<String, String> m = new HashMap<>();
        m.put("code", "394814009");
        m.put("value", "General practice");
        return m;
    }

    private static PractitionerFull practitioner() throws Exception {
        return fill(new PractitionerFull(), "id", "5001", "name", "Dr Jo Bloggs", "roleCode", "R0260",
                "roleDesc", "General Medical Practitioner", "organizationId", "7001");
    }

    private static ConditionFull condition(boolean problem) throws Exception {
        return fill(new ConditionFull(), "id", 2001L, "patientId", 1001L, "date", date("2012-03-04"),
                "code", "44054006", "name", "Type 2 diabetes mellitus", "category", "Problem", "encounterId", 6001L,
                "problem", problem, "codeURL", "http://snomed.info/sct", "orgId", 7001L,
                "problemEndDate", problem ? "" : "2013-01-01", "practitionerId", 5001L,
                // the DAL's IF(ISNULL(problem_end_date), 'active', 'resolved')
                "clinicalStatus", problem ? "active" : "resolved");
    }

    private static MedicationStatementFull medicationStatement(String cancellationDate) throws Exception {
        return fill(new MedicationStatementFull(), "id", 4001L, "patientId", 1001L, "nhsNumber", "9434765919",
                "name", "Metformin 500mg tablets", "code", "325278007", "valueDateTime", "", "status", 1,
                "date", "2019-01-10", "dose", "One tablet twice a day", "practitionerId", 5001L,
                "organizationId", 7001L, "cancellationDate", cancellationDate, "lastIssueDate", "2019-02-01",
                "codeURL", "https://dmd.nhs.uk", "qValue", 56.0, "qUnit", "tablet");
    }

    private static ObservationFull observation(boolean quantity) throws Exception {
        return fill(new ObservationFull(), "id", quantity ? 2101L : 2102L, "patientId", 1001L,
                "date", date("2022-04-05"), "dateStr", "2022-04-05 09:35:00", "dateRecorded", "2022-04-05",
                "description", quantity ? "" : "Non-smoker",
                "resultValue", quantity ? 7.4 : 0.0, "resultValueUnits", quantity ? "mmol/L" : null,
                "code", quantity ? "1022191000000100" : "8392000",
                "name", quantity ? "Serum HbA1c level" : "Non-smoker", "codeURL", "http://snomed.info/sct",
                "organizationId", 7001L, "practitionerId", 5001L, "encounterId", 6001L,
                "category", "http://endhealth.info/im#VSET_VitalSigns", "categoryCode", "laboratory",
                "categoryText", "Laboratory", "parentObservationId", 0L,
                "resultConceptCode", "", "resultConceptDescription", "", "resultConceptUrl", "");
    }

    /** answers the builders' DAL lookups without a database */
    static class FakeDal extends JDBCDAL {
        @Override
        public String getDescriptionFromObservation(Long id) {
            return "Diabetes reviewed annually";
        }

        @Override
        public String[] getReligion(long patientId) {
            return new String[]{"1020", "Church of England"};
        }

        @Override
        public String[] getLanguage(long patientId) {
            return new String[]{"en", "English"};
        }

        @Override
        public String getJsonValueFromObservationAdditional(Long id) {
            return id == 2101L
                    ? "[{\"low\":{\"value\":4.0,\"comparator\":\">=\",\"unit\":\"mmol/L\"},"
                    + "\"high\":{\"value\":6.0,\"comparator\":\"<=\",\"unit\":\"mmol/L\"}}]"
                    : null;
        }
    }

    private static Date date(String isoDate) throws Exception {
        return new SimpleDateFormat("yyyy-MM-dd").parse(isoDate);
    }

    /** sets fields by name (the models mix fluent and plain setters); an unknown name fails the test */
    static <T> T fill(T target, Object... nameValues) throws Exception {
        for (int i = 0; i < nameValues.length; i += 2) {
            String name = (String) nameValues[i];
            Field f = findField(target.getClass(), name);
            f.setAccessible(true);
            f.set(target, nameValues[i + 1]);
        }
        return target;
    }

    private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // try the superclass
            }
        }
        throw new NoSuchFieldException(type.getSimpleName() + "." + name);
    }

    // ------------------------------------------------------------------ comparison

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();

    /** one layout whatever HAPI's pretty printer does; keys stay in HAPI's order, numbers as written */
    static String canonical(String json) throws Exception {
        com.fasterxml.jackson.databind.JsonNode tree = JSON.reader()
                .with(com.fasterxml.jackson.databind.DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .readTree(json);
        return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(tree);
    }

    static String normalise(String json) {
        java.time.LocalDate today = java.time.LocalDate.now(java.time.ZoneId.of("Europe/London"));
        for (java.time.LocalDate d : List.of(today, today.minusDays(1))) {
            json = json.replaceAll("\"" + d + "T[0-9:.]+(Z|[+-][0-9]{2}:[0-9]{2})\"", "\"NOW\"");
        }
        Map<String, String> ids = new LinkedHashMap<>();
        Matcher m = UUID_PATTERN.matcher(json);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String placeholder = ids.computeIfAbsent(m.group(), k -> "UUID-" + (ids.size() + 1));
            m.appendReplacement(out, placeholder);
        }
        m.appendTail(out);
        return out.toString().replace("\r\n", "\n").stripTrailing() + "\n";
    }

    @TestFactory
    List<DynamicTest> everyBuilderMatchesItsGoldenFile() {
        List<DynamicTest> tests = new ArrayList<>();
        for (Map.Entry<String, Callable<IBaseResource>> e : cases().entrySet()) {
            tests.add(DynamicTest.dynamicTest(e.getKey(), () -> {
                IBaseResource resource = e.getValue().call();
                assertNotNull(resource, e.getKey() + " builder returned null");
                String actual = normalise(canonical(FHIR.newJsonParser().encodeResourceToString(resource)));
                Path file = GOLDEN.resolve(e.getKey() + ".json");
                if (UPDATE) {
                    Files.createDirectories(GOLDEN);
                    Files.writeString(file, actual, StandardCharsets.UTF_8);
                    return;
                }
                assertTrue(Files.exists(file), "no golden file " + file + ": run with -Dgolden.update=true and review it");
                String expected = Files.readString(file, StandardCharsets.UTF_8).replace("\r\n", "\n");
                assertEquals(expected, actual, "STU3 output of " + e.getKey() + " changed (golden file " + file
                        + "). If intended, regenerate with -Dgolden.update=true and review the diff");
            }));
        }
        return tests;
    }

    @org.junit.jupiter.api.Test
    void normaliseNumbersIdsByFirstAppearance() {
        String a = "11111111-2222-3333-4444-555555555555";
        String b = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee";
        assertEquals("{\"id\":\"UUID-1\",\"ref\":\"Patient/UUID-2\",\"again\":\"UUID-1\"}\n",
                normalise("{\"id\":\"" + a + "\",\"ref\":\"Patient/" + b + "\",\"again\":\"" + a + "\"}"));
    }

    @org.junit.jupiter.api.Test
    void normaliseHidesOnlyTodaysTimestamps() {
        String today = java.time.LocalDate.now(java.time.ZoneId.of("Europe/London")).toString();
        assertEquals("{\"date\":\"NOW\",\"old\":\"2019-01-10T00:00:00+00:00\"}\n",
                normalise("{\"date\":\"" + today + "T09:26:38+00:00\",\"old\":\"2019-01-10T00:00:00+00:00\"}"));
    }

    @org.junit.jupiter.api.Test
    void everyGoldenFileHasACase() throws Exception {
        if (!Files.isDirectory(GOLDEN)) {
            return;
        }
        Set<String> names = cases().keySet();
        try (var files = Files.list(GOLDEN)) {
            List<String> orphans = files.map(p -> p.getFileName().toString().replaceFirst("\\.json$", ""))
                    .filter(n -> !names.contains(n)).sorted().toList();
            assertTrue(orphans.isEmpty(), "golden files without a case (remove them): " + orphans);
        }
    }
}
