package org.endeavourhealth.getFHIRRecordAPI.api.endpoints;

import org.endeavourhealth.getFHIRRecordAPI.api.models.ResourceNotFoundException;
import org.endeavourhealth.getFHIRRecordAPI.api.process.OpenEhrApi;
import org.endeavourhealth.getFHIRRecordAPI.api.process.validator.NhsNumberCheck;
import org.endeavourhealth.getFHIRRecordAPI.api.process.validator.NhsNumberValidator;
import org.endeavourhealth.getFHIRRecordAPI.api.process.validator.NhsNumberValidator.ValidationResult;
import org.json.simple.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("openehr")
public class OpenEhrEndpoint {

    private static final Logger LOG = LoggerFactory.getLogger(OpenEhrEndpoint.class);

    private static final String RM_JSON = "application/x-openehr-rm-json";

    @GET
    @Path("/compositions/{nhsNumber}")
    @Produces({RM_JSON, MediaType.APPLICATION_JSON})
    public Response getCompositions(
            @PathParam("nhsNumber") String nhsNumber,
            @QueryParam("dob") String dob,
            @QueryParam("since") String since,
            @QueryParam("until") String until,
            @Context HttpServletRequest httpRequest) throws Exception {

        LOG.info("OpenEHR GET compositions for NHS: {}", maskNhs(nhsNumber));

        ValidationResult result = NhsNumberCheck.validate(nhsNumber);
        if (!result.isValid()) {
            LOG.warn("Invalid NHS number '{}': {}", maskNhs(nhsNumber), result.getMessage());
            return Response.status(Response.Status.BAD_REQUEST)
                    .type(MediaType.APPLICATION_JSON)
                    .entity(buildError(result.getMessage()))
                    .build();
        }

        String userId = httpRequest.getHeader("user_id");

        OpenEhrApi api = new OpenEhrApi();
        try {
            JSONObject json = api.handleRequest(nhsNumber, dob, userId);
            return Response.ok(json.toJSONString()).type(RM_JSON).build();
        } catch (ResourceNotFoundException e) {
            return Response.status(Response.Status.NOT_FOUND)
                    .type(MediaType.APPLICATION_JSON)
                    .entity(buildError(e.getMessage()))
                    .build();
        } catch (Exception e) {
            LOG.error("Error building OpenEHR compositions", e);
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .type(MediaType.APPLICATION_JSON)
                    .entity(buildError("Internal error: " + e.getMessage()))
                    .build();
        }
    }

    @GET
    @Path("/compositions/{nhsNumber}/{encounterId}")
    @Produces({RM_JSON, MediaType.APPLICATION_JSON})
    public Response getComposition(
            @PathParam("nhsNumber") String nhsNumber,
            @PathParam("encounterId") Long encounterId,
            @QueryParam("dob") String dob,
            @Context HttpServletRequest httpRequest) throws Exception {

        LOG.info("OpenEHR GET composition {} for NHS: {}", encounterId, maskNhs(nhsNumber));

        ValidationResult result = NhsNumberCheck.validate(nhsNumber);
        if (!result.isValid()) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .type(MediaType.APPLICATION_JSON)
                    .entity(buildError(result.getMessage()))
                    .build();
        }

        String userId = httpRequest.getHeader("user_id");

        OpenEhrApi api = new OpenEhrApi();
        try {
            JSONObject json = api.handleRequestByEncounter(nhsNumber, dob, encounterId, userId);
            return Response.ok(json.toJSONString()).type(RM_JSON).build();
        } catch (ResourceNotFoundException e) {
            return Response.status(Response.Status.NOT_FOUND)
                    .type(MediaType.APPLICATION_JSON)
                    .entity(buildError(e.getMessage()))
                    .build();
        } catch (Exception e) {
            LOG.error("Error building OpenEHR composition", e);
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .type(MediaType.APPLICATION_JSON)
                    .entity(buildError("Internal error: " + e.getMessage()))
                    .build();
        }
    }

    private String maskNhs(String nhs) {
        if (nhs == null || nhs.length() < 4) return "****";
        return "******" + nhs.substring(nhs.length() - 4);
    }

    private JSONObject buildError(String message) {
        JSONObject error = new JSONObject();
        error.put("error", message);
        return error;
    }
}
