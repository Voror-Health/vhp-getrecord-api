package org.endeavourhealth.getFHIRRecordAPI.api.process.r4;

import java.util.HashMap;
import java.util.Map;

/**
 * The tables behind {@link UkCoreAdapter} (docs/getrecord-fhir-r4.md §5). UK Core names and URLs were checked against
 * the {@code fhir.r4.ukcore.stu2} 2.0.2 package on 2026-12-08.
 */
public final class UkCoreMappings {

    private UkCoreMappings() {
    }

    static final String UK = "https://fhir.hl7.org.uk/StructureDefinition/";

    /** resource type → UK Core profile. Types missing here (Flag, EpisodeOfCare) have no UK Core profile: base R4 */
    static final Map<String, String> PROFILES = new HashMap<>();

    static {
        for (String type : new String[]{"Patient", "Organization", "Practitioner", "PractitionerRole", "Location",
                "Condition", "List", "AllergyIntolerance", "MedicationStatement", "MedicationRequest", "Medication",
                "Immunization", "Observation", "DiagnosticReport", "Encounter", "Appointment", "Procedure",
                "FamilyMemberHistory", "ServiceRequest"}) {
            PROFILES.put(type, UK + "UKCore-" + type);
        }
    }

    // extensions in the STU3 output
    static final String CC = "https://fhir.hl7.org.uk/STU3/StructureDefinition/";
    static final String CC_ETHNIC_CATEGORY = CC + "Extension-CareConnect-EthnicCategory-1";
    static final String CC_RELIGION = CC + "Extension-CareConnect-ReligiousAffiliation-1";
    static final String CC_REGISTRATION_DETAILS = CC + "Extension-CareConnect-RegistrationDetails-1";
    static final String CC_LAST_ISSUE_DATE = CC + "Extension-CareConnect-MedicationStatementLastIssueDate-1";
    static final String CC_QUANTITY_TEXT = CC + "Extension-CareConnect-MedicationQuantityText-1";
    static final String CC_PRESCRIPTION_TYPE = CC + "Extension-CareConnect-PrescriptionType-1";
    static final String CC_VACCINATION_PROCEDURE = org.endeavourhealth.getFHIRRecordAPI.api.resources.Immunization.VACCINATION_PROCEDURE;
    static final String CC_DATE_RECORDED = "https://fhir.nhs.uk/STU3/StructureDefinition/Extension-CareConnect-GPC-DateRecorded-1";
    static final String UKCR_ROLE_CODE = "http://fhir.hl7.org.uk/STU3/StructureDefinition/UKCR-PractitionerRole-Code";
    static final String UKCR_ROLE_DESCRIPTION = "http://fhir.hl7.org.uk/STU3/StructureDefinition/UKCR-PractitionerRole-Description";
    static final String UKCR_ORGANIZATION = "http://fhir.hl7.org.uk/STU3/StructureDefinition/UKCR-PractitionerOrganization";
    /** the Observation builder's extension (a relative URL, invalid in FHIR) */
    static final String OBS_DESCRIPTION = "descriptionDisplay";

    // their R4 / UK Core replacements
    static final String UK_ETHNIC_CATEGORY = UK + "Extension-UKCore-EthnicCategory";
    static final String UK_LAST_ISSUE_DATE = UK + "Extension-UKCore-MedicationStatementLastIssueDate";
    static final String R4_RELIGION = "http://hl7.org/fhir/StructureDefinition/patient-religion";
    static final String UK_VACCINATION_PROCEDURE = UK + "Extension-UKCore-VaccinationProcedure";
    static final String DATA_ABSENT_REASON = "http://hl7.org/fhir/StructureDefinition/data-absent-reason";
    static final String V3_ROLE_CODE = "http://terminology.hl7.org/CodeSystem/v3-RoleCode";
    /** URL prefix of the converter's extensions for STU3 data R4 has no element for */
    static final String R3_VERSION_EXTENSION = "http://hl7.org/fhir/3.0/StructureDefinition/extension-";

    /** local code system marking a GP registration EpisodeOfCare (the ACUTE EpisodeOfCare resources have other types) */
    static final String EPISODE_TYPE_SYSTEM = "http://endeavourhealth.org/fhir/CodeSystem/episode-of-care-type";
    static final String EPISODE_TYPE_GP_REGISTRATION = "gp-registration";
    /**
     * SDS job role codes: UK Core 2.0.2 has no code system for them, so the STU3 CareConnect one (the system the
     * PractitionerRole builder uses) is kept rather than inventing a URL
     */
    static final String SDS_JOB_ROLE_SYSTEM = "https://fhir.hl7.org.uk/STU3/CodeSystem/CareConnect-SDSJobRoleName-1";

    /** coding systems that changed name between STU3 and R4 (or were wrong in the STU3 output) */
    static final Map<String, String> CODE_SYSTEMS = Map.of(
            "http://hl7.org/fhir/language", "urn:ietf:bcp:47",
            "http://hl7.org/fhir/STU3/v2/0276/index.html", "http://terminology.hl7.org/CodeSystem/v2-0276");

    /** one ODS identifier system (the STU3 output uses two) */
    static final Map<String, String> IDENTIFIER_SYSTEMS = Map.of(
            "https://fhir.nhs.uk/Id/ODS-Code", "https://fhir.nhs.uk/Id/ods-organization-code");

    static final String UCUM = "http://unitsofmeasure.org";

    /** see {@link org.endeavourhealth.getFHIRRecordAPI.api.resources.Ucum} (shared with the STU3 builders since step 4) */
    static String ucumCode(String unit) {
        return org.endeavourhealth.getFHIRRecordAPI.api.resources.Ucum.code(unit);
    }
}
