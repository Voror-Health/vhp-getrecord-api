package org.endeavourhealth.getFHIRRecordAPI.api.endpoints;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
import java.util.*;

@Path("api/v2/ontologies/nhs/object-types")
public class PalantirObjectTypesEndpoint {
    private static final Logger LOG = LoggerFactory.getLogger(PalantirObjectTypesEndpoint.class);

    private static final String ONTOLOGY_RID = "ri.ontology.main.ontology.nhs";
    private static final String PATIENT_TYPE_RID = "ri.ontology.main.object-type.patient";
    private static final String FHIRRECORD_TYPE_RID = "ri.ontology.main.object-type.fhirrecord";

    /**
     * Lists all available object types in the NHS ontology.
     *
     * Example request:
     *   GET /api/v2/ontologies/nhs/object-types
     *   Headers: Authorization: Bearer <jwt-token>
     *
     * Example response:
     *   {
     *     "data": [
     *       {
     *         "apiName": "patient",
     *         "displayName": "Patient",
     *         "status": "ACTIVE",
     *         "description": "NHS patient record with flattened FHIR data",
     *         "primaryKey": "nhsNumber",
     *         "rid": "ri.ontology.main.object-type.patient",
     *         "properties": { ... }
     *       },
     *       {
     *         "apiName": "fhirrecord",
     *         "displayName": "FHIR Record",
     *         "status": "ACTIVE",
     *         "description": "Raw FHIR Bundle wrapped in Palantir OntologyObjectV2 envelope",
     *         "primaryKey": "nhsNumber",
     *         "rid": "ri.ontology.main.object-type.fhirrecord",
     *         "properties": { ... }
     *       }
     *     ]
     *   }
     *
     * cURL test example:
     *   curl -X GET "https://demo.discoverydataservice.net:8443/fhirAPI/api/v2/ontologies/nhs/object-types" \
     *     -H "Authorization: Bearer <jwt-token>"
     */
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public Response listObjectTypes(@Context HttpServletRequest request) {
        LOG.info("Palantir List Object Types called");

        if (!isAuthorized(request)) {
            return Response.status(401)
                    .entity("{\"error\":\"Missing or invalid authorization\"}")
                    .build();
        }

        List<Map<String, Object>> data = new ArrayList<>();
        data.add(buildPatientSummary());
        data.add(buildFhirRecordSummary());

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("data", data);

        return Response.ok().entity(response).build();
    }

    /**
     * Gets full metadata for a specific object type.
     *
     * Example request:
     *   GET /api/v2/ontologies/nhs/object-types/patient
     *   Headers: Authorization: Bearer <jwt-token>
     *
     * Example response:
     *   {
     *     "apiName": "patient",
     *     "displayName": "Patient",
     *     "pluralDisplayName": "Patients",
     *     "status": "ACTIVE",
     *     "description": "NHS patient record with flattened FHIR data",
     *     "primaryKey": "nhsNumber",
     *     "titleProperty": "lastName",
     *     "visibility": "NORMAL",
     *     "rid": "ri.ontology.main.object-type.patient",
     *     "properties": {
     *       "nhsNumber": {
     *         "dataType": { "type": "string" },
     *         "description": "NHS number for the patient",
     *         "rid": "ri.ontology.main.property.patient.nhsnumber"
     *       },
     *       "firstName": {
     *         "dataType": { "type": "string" },
     *         "description": "Patient first name",
     *         "rid": "ri.ontology.main.property.patient.firstname"
     *       },
     *       ...
     *     }
     *   }
     *
     * For fhirrecord:
     *   GET /api/v2/ontologies/nhs/object-types/fhirrecord
     *   Headers: Authorization: Bearer <jwt-token>
     *
     * Example response:
     *   {
     *     "apiName": "fhirrecord",
     *     "displayName": "FHIR Record",
     *     "pluralDisplayName": "FHIR Records",
     *     "status": "ACTIVE",
     *     "description": "Raw FHIR Bundle wrapped in Palantir OntologyObjectV2 envelope",
     *     "primaryKey": "nhsNumber",
     *     "titleProperty": "fhirBundle",
     *     "visibility": "NORMAL",
     *     "rid": "ri.ontology.main.object-type.fhirrecord",
     *     "properties": {
     *       "fhirBundle": {
     *         "dataType": { "type": "struct" },
     *         "description": "Raw FHIR Bundle containing the complete patient record",
     *         "rid": "ri.ontology.main.property.fhirrecord.fhirbundle"
     *       }
     *     }
     *   }
     *
     * cURL test examples:
     *   # Get patient object type metadata:
     *   curl -X GET "https://demo.discoverydataservice.net:8443/fhirAPI/api/v2/ontologies/nhs/object-types/patient" \
     *     -H "Authorization: Bearer <jwt-token>"
     *
     *   # Get fhirrecord object type metadata:
     *   curl -X GET "https://demo.discoverydataservice.net:8443/fhirAPI/api/v2/ontologies/nhs/object-types/fhirrecord" \
     *     -H "Authorization: Bearer <jwt-token>"
     *
     *   # Unknown object type returns 404:
     *   curl -X GET "https://demo.discoverydataservice.net:8443/fhirAPI/api/v2/ontologies/nhs/object-types/unknown" \
     *     -H "Authorization: Bearer <jwt-token>"
     */
    @GET
    @Path("{objectType}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getObjectTypes(
            @PathParam("objectType") String objectType,
            @Context HttpServletRequest request) {

        LOG.info("Palantir Get Object Type called - objectType={}", objectType);

        if (!isAuthorized(request)) {
            return Response.status(401)
                    .entity("{\"error\":\"Missing or invalid authorization\"}")
                    .build();
        }

        Map<String, Object> result;
        switch (objectType) {
            case "patient":
                result = buildPatientFull();
                break;
            case "fhirrecord":
                result = buildFhirRecordFull();
                break;
            default:
                return Response.status(404)
                        .entity("{\"error\":\"Object type '\" + objectType + \"' not found\"}")
                        .build();
        }

        return Response.ok().entity(result).build();
    }

    private boolean isAuthorized(HttpServletRequest request) {
        String userId = request.getHeader("user_id");
        return userId != null && !userId.isEmpty();
    }

    private Map<String, Object> buildPatientSummary() {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("apiName", "patient");
        summary.put("displayName", "Patient");
        summary.put("status", "ACTIVE");
        summary.put("description", "NHS patient record with flattened FHIR data");
        summary.put("primaryKey", "nhsNumber");
        summary.put("rid", PATIENT_TYPE_RID);
        summary.put("properties", buildPatientProperties());
        return summary;
    }

    private Map<String, Object> buildFhirRecordSummary() {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("apiName", "fhirrecord");
        summary.put("displayName", "FHIR Record");
        summary.put("status", "ACTIVE");
        summary.put("description", "Raw FHIR Bundle wrapped in Palantir OntologyObjectV2 envelope");
        summary.put("primaryKey", "nhsNumber");
        summary.put("rid", FHIRRECORD_TYPE_RID);
        summary.put("properties", buildFhirRecordProperties());
        return summary;
    }

    private Map<String, Object> buildPatientFull() {
        Map<String, Object> full = new LinkedHashMap<>();
        full.put("apiName", "patient");
        full.put("displayName", "Patient");
        full.put("pluralDisplayName", "Patients");
        full.put("status", "ACTIVE");
        full.put("description", "NHS patient record with flattened FHIR data");
        full.put("primaryKey", "nhsNumber");
        full.put("titleProperty", "lastName");
        full.put("visibility", "NORMAL");
        full.put("rid", PATIENT_TYPE_RID);
        full.put("properties", buildPatientProperties());
        return full;
    }

    private Map<String, Object> buildFhirRecordFull() {
        Map<String, Object> full = new LinkedHashMap<>();
        full.put("apiName", "fhirrecord");
        full.put("displayName", "FHIR Record");
        full.put("pluralDisplayName", "FHIR Records");
        full.put("status", "ACTIVE");
        full.put("description", "Raw FHIR Bundle wrapped in Palantir OntologyObjectV2 envelope");
        full.put("primaryKey", "nhsNumber");
        full.put("titleProperty", "fhirBundle");
        full.put("visibility", "NORMAL");
        full.put("rid", FHIRRECORD_TYPE_RID);
        full.put("properties", buildFhirRecordProperties());
        return full;
    }

    private Map<String, Object> buildPatientProperties() {
        Map<String, Object> properties = new LinkedHashMap<>();

        properties.put("nhsNumber", property("ri.ontology.main.property.patient.nhsnumber",
                "NHS number for the patient", "string"));
        properties.put("title", property("ri.ontology.main.property.patient.title",
                "Patient title (Mr/Mrs/Miss/Ms)", "string"));
        properties.put("firstName", property("ri.ontology.main.property.patient.firstname",
                "Patient first name", "string"));
        properties.put("lastName", property("ri.ontology.main.property.patient.lastname",
                "Patient last name / family name", "string"));
        properties.put("gender", property("ri.ontology.main.property.patient.gender",
                "Patient gender", "string"));
        properties.put("dateOfBirth", property("ri.ontology.main.property.patient.dateofbirth",
                "Patient date of birth", "date"));
        properties.put("dateOfDeath", property("ri.ontology.main.property.patient.dateofdeath",
                "Patient date of death (if applicable)", "date"));
        properties.put("addressLine1", property("ri.ontology.main.property.patient.addressline1",
                "First line of patient address", "string"));
        properties.put("addressLine2", property("ri.ontology.main.property.patient.addressline2",
                "Second line of patient address", "string"));
        properties.put("addressLine3", property("ri.ontology.main.property.patient.addressline3",
                "Third line of patient address", "string"));
        properties.put("addressLine4", property("ri.ontology.main.property.patient.addressline4",
                "Fourth line of patient address", "string"));
        properties.put("city", property("ri.ontology.main.property.patient.city",
                "Patient city / town", "string"));
        properties.put("postcode", property("ri.ontology.main.property.patient.postcode",
                "Patient postal code", "string"));
        properties.put("phone", property("ri.ontology.main.property.patient.phone",
                "Patient home phone number", "string"));
        properties.put("mobile", property("ri.ontology.main.property.patient.mobile",
                "Patient mobile phone number", "string"));
        properties.put("email", property("ri.ontology.main.property.patient.email",
                "Patient email address", "string"));
        properties.put("religion", property("ri.ontology.main.property.patient.religion",
                "Patient religious affiliation", "struct"));
        properties.put("registrationPeriod", property("ri.ontology.main.property.patient.registrationperiod",
                "GP registration period with start and end dates", "struct"));
        properties.put("preferredLanguage", property("ri.ontology.main.property.patient.preferredlanguage",
                "Patient preferred language", "struct"));
        properties.put("ethnicity", property("ri.ontology.main.property.patient.ethnicity",
                "Patient ethnicity", "string"));
        properties.put("observations", property("ri.ontology.main.property.patient.observations",
                "Vital signs and clinical observations", "array"));
        properties.put("conditions", property("ri.ontology.main.property.patient.conditions",
                "Medical conditions and problems", "array"));
        properties.put("allergies", property("ri.ontology.main.property.patient.allergies",
                "Known allergies and intolerances", "array"));
        properties.put("medications", property("ri.ontology.main.property.patient.medications",
                "Current and past medications", "array"));
        properties.put("encounters", property("ri.ontology.main.property.patient.encounters",
                "Clinical encounters and visits", "array"));
        properties.put("immunizations", property("ri.ontology.main.property.patient.immunizations",
                "Vaccination and immunization records", "array"));
        properties.put("appointments", property("ri.ontology.main.property.patient.appointments",
                "Scheduled and past appointments", "array"));
        properties.put("procedures", property("ri.ontology.main.property.patient.procedures",
                "Clinical procedures performed", "array"));
        properties.put("familyHistory", property("ri.ontology.main.property.patient.familyhistory",
                "Family medical history", "array"));
        properties.put("referrals", property("ri.ontology.main.property.patient.referrals",
                "Referrals to specialists and services", "array"));
        properties.put("alerts", property("ri.ontology.main.property.patient.alerts",
                "Clinical alerts and flags", "array"));
        properties.put("organizations", property("ri.ontology.main.property.patient.organizations",
                "Related healthcare organizations", "struct"));
        properties.put("practitioners", property("ri.ontology.main.property.patient.practitioners",
                "Related healthcare practitioners", "struct"));

        return properties;
    }

    private Map<String, Object> buildFhirRecordProperties() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("fhirBundle", property("ri.ontology.main.property.fhirrecord.fhirbundle",
                "Raw FHIR Bundle containing the complete patient record", "struct"));
        return properties;
    }

    private Map<String, Object> property(String rid, String description, String type) {
        Map<String, Object> prop = new LinkedHashMap<>();
        prop.put("dataType", Collections.singletonMap("type", type));
        prop.put("description", description);
        prop.put("rid", rid);
        return prop;
    }
}
