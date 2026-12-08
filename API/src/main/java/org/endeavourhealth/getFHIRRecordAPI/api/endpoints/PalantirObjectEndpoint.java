package org.endeavourhealth.getFHIRRecordAPI.api.endpoints;

import org.endeavourhealth.getFHIRRecordAPI.api.models.Params;
import org.endeavourhealth.getFHIRRecordAPI.api.models.Parameter;
import org.endeavourhealth.getFHIRRecordAPI.api.models.ValueIdentifier;
import org.endeavourhealth.getFHIRRecordAPI.api.process.FhirApi;
import org.endeavourhealth.getFHIRRecordAPI.api.process.PalantirBundleMapper;
import org.endeavourhealth.getFHIRRecordAPI.api.process.validator.NhsNumberCheck;
import org.endeavourhealth.getFHIRRecordAPI.api.process.validator.NhsNumberValidator;
import org.endeavourhealth.getFHIRRecordAPI.api.process.validator.NhsNumberValidator.ValidationResult;
import org.json.simple.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
import java.util.*;

@Path("api/v2/ontologies/nhs/objects")
public class PalantirObjectEndpoint {
    private static final Logger LOG = LoggerFactory.getLogger(PalantirObjectEndpoint.class);

    /**
     * Returns patient data flattened into Palantir OntologyObjectV2 format.
     *
     * Example request:
     *   GET /api/v2/ontologies/nhs/objects/patient/8010502928
     *   Headers: Authorization: Bearer <jwt-token>
     *
     * Example response:
     *   {
     *     "__rid": "ri.phonograph2-objects.main.object.8010502928",
     *     "__primaryKey": "8010502928",
     *     "__apiName": "Patient",
     *     "nhsNumber": "8010502928",
     *     "firstName": "Karen",
     *     "lastName": "North",
     *     "gender": "female",
     *     "dateOfBirth": "1950-12-14",
     *     "observations": [...],
     *     "conditions": [...],
     *     ...
     *   }
     *
     * With select query param (returns only requested properties):
     *   GET /api/v2/ontologies/nhs/objects/patient/8010502928?select=firstName&select=lastName
     *   {
     *     "__primaryKey": "8010502928",
     *     "__apiName": "Patient",
     *     "firstName": "Karen",
     *     "lastName": "North"
     *   }
     *
     * With excludeRid=true:
     *   GET /api/v2/ontologies/nhs/objects/patient/8010502928?excludeRid=true
     *   {
     *     "__primaryKey": "8010502928",
     *     "__apiName": "Patient",
     *     "nhsNumber": "8010502928",
     *     ...
     *   }
     *
     * cURL test examples:
     *   # Full patient object:
     *   curl -X GET "https://demo.discoverydataservice.net:8443/fhirAPI/api/v2/ontologies/nhs/objects/patient/8010502928" \
     *     -H "Authorization: Bearer <jwt-token>"
     *
     *   # Select specific properties:
     *   curl -X GET "https://demo.discoverydataservice.net:8443/fhirAPI/api/v2/ontologies/nhs/objects/patient/8010502928?select=firstName&select=lastName&select=gender" \
     *     -H "Authorization: Bearer <jwt-token>"
     *
     *   # Exclude RID:
     *   curl -X GET "https://demo.discoverydataservice.net:8443/fhirAPI/api/v2/ontologies/nhs/objects/patient/8010502928?excludeRid=true" \
     *     -H "Authorization: Bearer <jwt-token>"
     */
    @GET
    @Path("patient/{primaryKey}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getObject(
            @PathParam("primaryKey") String primaryKey,
            @QueryParam("select") List<String> selectProperties,
            @QueryParam("excludeRid") Boolean excludeRid,
            @Context HttpServletRequest request) {

        LOG.info("Palantir GET Object called - primaryKey={}", maskNhsNumber(primaryKey));

        ValidationResult nhsResult = NhsNumberCheck.validate(primaryKey);
        if (!nhsResult.isValid()) {
            LOG.warn("Invalid NHS number '{}': {}", maskNhsNumber(primaryKey), nhsResult.getMessage());
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"error\":\"NHS number validation failed: " + nhsResult.getMessage() + "\"}")
                    .build();
        }
        LOG.info("NHS number '{}' validated successfully", maskNhsNumber(primaryKey));

        String userId = request.getHeader("user_id");
        LOG.info("User ID for Palantir request: {}", userId);

        if (userId == null || userId.isEmpty()) {
            return Response.status(401)
                    .entity("{\"error\":\"Missing or invalid authorization\"}")
                    .build();
        }

        try {
            Params params = buildParams(primaryKey);
            FhirApi fhirApi = new FhirApi();
            JSONObject bundleJson = fhirApi.handleRequest(params, userId);

            boolean excludeRidFlag = (excludeRid != null && excludeRid);
            Map<String, Object> palantirObject = PalantirBundleMapper.mapToFhirToPalantir(bundleJson, selectProperties, excludeRidFlag);

            return Response.ok().entity(palantirObject).build();

        } catch (Exception e) {
            LOG.error("Error processing Palantir GET Object request", e);
            String errorMsg = "Patient resource with id = '" + primaryKey + "' not found";
            if (e.getMessage() != null && !e.getMessage().contains("not found")) {
                errorMsg = "Resource error: " + e.getMessage();
            }
            return Response.status(jakarta.ws.rs.core.Response.Status.NOT_FOUND)
                    .entity("{\"error\":\"" + errorMsg + "\"}")
                    .build();
        }
    }

    /**
     * Returns raw FHIR Bundle wrapped in Palantir OntologyObjectV2 envelope.
     *
     * Example request:
     *   GET /api/v2/ontologies/nhs/objects/fhirrecord/8010502928
     *   Headers: Authorization: Bearer <jwt-token>
     *
     * Example response:
     *   {
     *     "__rid": "ri.phonograph2-objects.main.object.8010502928",
     *     "__primaryKey": "8010502928",
     *     "__apiName": "FhirRecord",
     *     "fhirBundle": { "resourceType": "Bundle", "type": "collection", "entry": [...] }
     *   }
     *
     * With excludeRid=true:
     *   GET /api/v2/ontologies/nhs/objects/fhirrecord/8010502928?excludeRid=true
     *   {
     *     "__primaryKey": "8010502928",
     *     "__apiName": "FhirRecord",
     *     "fhirBundle": { ... }
     *   }
     *
     * cURL test example:
     *   curl -X GET "https://demo.discoverydataservice.net:8443/fhirAPI/api/v2/ontologies/nhs/objects/fhirrecord/8010502928" \
     *     -H "Authorization: Bearer <jwt-token>"
     */
    @GET
    @Path("fhirrecord/{primaryKey}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getFhirRecord(
            @PathParam("primaryKey") String primaryKey,
            @QueryParam("excludeRid") Boolean excludeRid,
            @Context HttpServletRequest request) {

        LOG.info("Palantir GET FhirRecord called - primaryKey={}", maskNhsNumber(primaryKey));

        ValidationResult nhsResult = NhsNumberCheck.validate(primaryKey);
        if (!nhsResult.isValid()) {
            LOG.warn("Invalid NHS number '{}': {}", maskNhsNumber(primaryKey), nhsResult.getMessage());
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"error\":\"NHS number validation failed: " + nhsResult.getMessage() + "\"}")
                    .build();
        }
        LOG.info("NHS number '{}' validated successfully", maskNhsNumber(primaryKey));

        String userId = request.getHeader("user_id");
        LOG.info("User ID for Palantir FhirRecord request: {}", userId);

        if (userId == null || userId.isEmpty()) {
            return Response.status(401)
                    .entity("{\"error\":\"Missing or invalid authorization\"}")
                    .build();
        }

        try {
            Params params = buildParams(primaryKey);
            FhirApi fhirApi = new FhirApi();
            JSONObject bundleJson = fhirApi.handleRequest(params, userId);

            boolean excludeRidFlag = (excludeRid != null && excludeRid);
            Map<String, Object> result = new LinkedHashMap<>();

            if (!excludeRidFlag) {
                result.put("__rid", generateRid(primaryKey));
            }
            result.put("__primaryKey", primaryKey);
            result.put("__apiName", "FhirRecord");
            result.put("fhirBundle", bundleJson);

            return Response.ok().entity(result).build();

        } catch (Exception e) {
            LOG.error("Error processing Palantir GET FhirRecord request", e);
            String errorMsg = "Patient resource with id = '" + primaryKey + "' not found";
            if (e.getMessage() != null && !e.getMessage().contains("not found")) {
                errorMsg = "Resource error: " + e.getMessage();
            }
            return Response.status(jakarta.ws.rs.core.Response.Status.NOT_FOUND)
                    .entity("{\"error\":\"" + errorMsg + "\"}")
                    .build();
        }
    }

    private Params buildParams(String nhsNumber) {
        Params params = new Params();
        params.setResourceType("Parameters");

        List<Parameter> parameters = new ArrayList<>();

        Parameter nhsParam = new Parameter();
        nhsParam.setName("patientNHSNumber");
        ValueIdentifier nhsValue = new ValueIdentifier();
        nhsValue.setValue(nhsNumber);
        nhsValue.setSystem("https://fhir.hl7.org.uk/Id/nhs-number");
        nhsParam.setValueIdentifier(nhsValue);
        parameters.add(nhsParam);

        params.setParameter(parameters);
        return params;
    }

    static String generateRid(String nhsNumber) {
        return "ri.phonograph2-objects.main.object." + nhsNumber.replace("-", "");
    }

    static String maskNhsNumber(String nhsNumber) {
        if (nhsNumber == null || nhsNumber.length() < 4) {
            return "****";
        }
        return "******" + nhsNumber.substring(nhsNumber.length() - 4);
    }
}
