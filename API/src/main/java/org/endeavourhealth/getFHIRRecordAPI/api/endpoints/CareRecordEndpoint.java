package org.endeavourhealth.getFHIRRecordAPI.api.endpoints;

import ca.uhn.fhir.context.FhirContext;
import ca.uhn.fhir.parser.DataFormatException;
import ca.uhn.fhir.parser.IParser;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import org.endeavourhealth.getFHIRRecordAPI.api.models.Params;
import org.endeavourhealth.getFHIRRecordAPI.api.models.Parameter;
import org.endeavourhealth.getFHIRRecordAPI.api.models.ResourceNotFoundException;
import org.endeavourhealth.getFHIRRecordAPI.api.endpoints.FhirFormat.Choice;
import org.endeavourhealth.getFHIRRecordAPI.api.endpoints.FhirFormat.Version;
import org.endeavourhealth.getFHIRRecordAPI.api.process.FhirApi;
import org.endeavourhealth.getFHIRRecordAPI.api.process.r4.R4Output;
import org.endeavourhealth.getFHIRRecordAPI.api.process.validator.NhsNumberCheck;
import org.endeavourhealth.getFHIRRecordAPI.api.process.validator.NhsNumberValidator.ValidationResult;
import org.hl7.fhir.dstu3.model.OperationOutcome;
import org.hl7.fhir.dstu3.model.OperationOutcome.IssueSeverity;
import org.hl7.fhir.dstu3.model.OperationOutcome.IssueType;
import org.hl7.fhir.dstu3.model.Parameters;
import org.hl7.fhir.instance.model.api.IBaseResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
import java.io.IOException;
import java.util.Scanner;
import java.util.UUID;

/**
 * {@code POST /patient/$getstructuredrecord} (CareConnect GetStructuredRecord, FHIR STU3; R4 on request).
 *
 * <p>VHP, 2026-12-08: content negotiation (see {@link FhirFormat}). The request may be FHIR JSON or XML; the response
 * format comes from {@code _format} or {@code Accept} and defaults to {@code application/json} as before. Every error
 * is an OperationOutcome in the negotiated format (the original sent plain text for 404/500). {@code fhirVersion=4.0}
 * gives the R4 / UK Core form (docs/getrecord-fhir-r4.md); {@link R4CareRecordEndpoint} serves it at
 * {@code /R4/patient/$getstructuredrecord}.</p>
 */
@Path("patient")
public class CareRecordEndpoint {
    private static final Logger LOG = LoggerFactory.getLogger(CareRecordEndpoint.class);

    /** thread-safe and expensive to create, so one per webapp */
    static final FhirContext FHIR = FhirContext.forDstu3();

    @POST
    @Path("/$getstructuredrecord")
    public Response postFhir(@Context HttpServletRequest httpServletRequest,
                             @QueryParam("_format") String formatParam,
                             @HeaderParam(HttpHeaders.ACCEPT) String accept,
                             @HeaderParam(HttpHeaders.CONTENT_TYPE) String contentType) {
        return handle(httpServletRequest, formatParam, accept, contentType, null);
    }

    /**
     * The operation for both paths. {@code pathVersion} is null for {@code /patient} (STU3 unless the caller asks for
     * R4) and R4 for {@code /R4/patient}.
     */
    static Response handle(HttpServletRequest httpServletRequest, String formatParam, String accept, String contentType,
                           Version pathVersion) {
        LOG.debug("getFhir POST");
        LOG.info("in the API now");

        Choice responseFormat = FhirFormat.forResponse(formatParam, accept, pathVersion);
        if (responseFormat == null) {
            Version shown = pathVersion == null ? Version.STU3 : pathVersion;
            return outcome(Response.Status.NOT_ACCEPTABLE, new Choice(FhirFormat.JSON, shown), IssueType.NOTSUPPORTED,
                    "Cannot produce the requested format (_format=" + formatParam + ", Accept=" + accept
                            + "). Supported: application/fhir+json, application/json, application/fhir+xml,"
                            + " application/xml; " + (pathVersion == Version.R4
                            ? "this path serves FHIR R4 only (fhirVersion=4.0)"
                            : "FHIR STU3 (fhirVersion=3.0, the default) or R4 (fhirVersion=4.0)"));
        }
        Choice requestFormat = FhirFormat.forRequest(contentType, pathVersion);
        if (requestFormat == null) {
            return outcome(Response.Status.UNSUPPORTED_MEDIA_TYPE, responseFormat, IssueType.NOTSUPPORTED,
                    "Unsupported Content-Type " + contentType + ". Send FHIR Parameters as application/fhir+json,"
                            + " application/json, application/fhir+xml or application/xml");
        }

        String userId = httpServletRequest.getHeader("user_id");

        Params params;
        try {
            params = readParams(extractRequestBody(httpServletRequest), requestFormat);
        } catch (DataFormatException | JsonParseException e) {
            LOG.warn("Unreadable $getstructuredrecord request ({}): {}", requestFormat.format().mediaType(), e.getMessage());
            return outcome(Response.Status.BAD_REQUEST, responseFormat, IssueType.STRUCTURE,
                    "The request body is not a readable FHIR Parameters resource (" + requestFormat.format().mediaType() + ")");
        }
        if (params == null) {
            return outcome(Response.Status.BAD_REQUEST, responseFormat, IssueType.REQUIRED,
                    "The request body is empty: send a FHIR Parameters resource");
        }

        String nhsNumber = extractNhsNumber(params);
        if (nhsNumber != null) {
            ValidationResult result = NhsNumberCheck.validate(nhsNumber);
            if (!result.isValid()) {
                LOG.warn("Invalid NHS number '{}': {}", maskNhsNumber(nhsNumber), result.getMessage());
                return outcome(Response.Status.BAD_REQUEST, responseFormat, IssueType.INVALID,
                        "NHS number validation failed: " + result.getMessage());
            }
            LOG.info("NHS number '{}' validated successfully", maskNhsNumber(nhsNumber));
        }

        FhirApi api = new FhirApi();
        try {
            return bundle(api.handleRequestBundle(params, userId), responseFormat);
        } catch (ResourceNotFoundException e) {
            return outcome(Response.Status.NOT_FOUND, responseFormat, IssueType.NOTFOUND, e.getMessage());
        } catch (Exception e) {
            // generic to the caller (the original sent e.getMessage(), which can carry SQL or config details);
            // the reference ties the response to the full error in the log
            String reference = UUID.randomUUID().toString();
            LOG.error("$getstructuredrecord failed, reference {}", reference, e);
            return outcome(Response.Status.INTERNAL_SERVER_ERROR, responseFormat, IssueType.EXCEPTION,
                    internalErrorMessage(reference));
        }
    }

    /**
     * JSON goes to Gson as it always did (the original's lenient parsing is kept); the parameters used are the same in
     * STU3 and R4. XML is parsed by HAPI into a Parameters resource of the request's FHIR version and handed on as
     * JSON, so all reach the same code.
     */
    static Params readParams(String body, Choice format) {
        if (body == null || body.isBlank()) {
            return null;
        }
        String json = body;
        if (!format.format().isJson()) {
            if (format.version() == Version.R4) {
                org.hl7.fhir.r4.model.Parameters parameters =
                        R4Output.FHIR_R4.newXmlParser().parseResource(org.hl7.fhir.r4.model.Parameters.class, body);
                json = R4Output.FHIR_R4.newJsonParser().encodeResourceToString(parameters);
            } else {
                Parameters parameters = FHIR.newXmlParser().parseResource(Parameters.class, body);
                json = FHIR.newJsonParser().encodeResourceToString(parameters);
            }
        }
        return new Gson().fromJson(json, Params.class);
    }

    static Params readParams(String body, FhirFormat format) {
        return readParams(body, new Choice(format, Version.STU3));
    }

    /**
     * The bundle encoded once by HAPI in the negotiated format and version (since 2026-12-08; before, it went HAPI JSON
     * → json-simple → Jackson, which also lost FHIR's element order). JSON is compact, as Jackson wrote it; XML is
     * pretty. R4 is the STU3 bundle converted to R4 / UK Core ({@link R4Output}).
     */
    static Response bundle(org.hl7.fhir.dstu3.model.Bundle bundle, Choice format) {
        IBaseResource out = bundle;
        FhirContext ctx = FHIR;
        if (format.version() == Version.R4) {
            out = R4Output.toR4(bundle);
            ctx = R4Output.FHIR_R4;
        }
        IParser parser = format.format().isJson() ? ctx.newJsonParser() : ctx.newXmlParser().setPrettyPrint(true);
        return Response.ok(parser.encodeResourceToString(out), format.contentType()).build();
    }

    static Response bundle(org.hl7.fhir.dstu3.model.Bundle bundle, FhirFormat format) {
        return bundle(bundle, new Choice(format, Version.STU3));
    }

    static String internalErrorMessage(String reference) {
        return "An internal error occurred while building the record. Reference: " + reference;
    }

    static Response outcome(Response.Status status, Choice format, IssueType type, String message) {
        return Response.status(status)
                .type(format.contentType())
                .entity(encodeOutcome(format, type, message))
                .build();
    }

    /** an OperationOutcome in the negotiated format and version */
    static String encodeOutcome(Choice format, IssueType type, String message) {
        IBaseResource out;
        FhirContext ctx;
        if (format.version() == Version.R4) {
            org.hl7.fhir.r4.model.OperationOutcome oo = new org.hl7.fhir.r4.model.OperationOutcome();
            oo.addIssue()
                    .setSeverity(org.hl7.fhir.r4.model.OperationOutcome.IssueSeverity.ERROR)
                    .setCode(org.hl7.fhir.r4.model.OperationOutcome.IssueType.fromCode(type.toCode()))
                    .setDiagnostics(message)
                    .getDetails().setText(message);
            out = oo;
            ctx = R4Output.FHIR_R4;
        } else {
            OperationOutcome oo = new OperationOutcome();
            OperationOutcome.OperationOutcomeIssueComponent issue = oo.addIssue()
                    .setSeverity(IssueSeverity.ERROR)
                    .setCode(type)
                    .setDiagnostics(message);
            // details.text as well: the original NHS-number outcome put its message there
            issue.getDetails().setText(message);
            out = oo;
            ctx = FHIR;
        }
        IParser parser = format.format().isJson() ? ctx.newJsonParser() : ctx.newXmlParser();
        return parser.setPrettyPrint(true).encodeResourceToString(out);
    }

    static String encodeOutcome(FhirFormat format, IssueType type, String message) {
        return encodeOutcome(new Choice(format, Version.STU3), type, message);
    }

    static String extractRequestBody(HttpServletRequest request) {
        if ("POST".equalsIgnoreCase(request.getMethod())) {
            try (Scanner s = new Scanner(request.getInputStream(), "UTF-8").useDelimiter("\\A")) {
                return s.hasNext() ? s.next() : "";
            } catch (IOException e) {
                LOG.warn("Could not read the request body", e);
            }
        }
        return "";
    }

    static String extractNhsNumber(Params params) {
        if (params == null || params.getParameter() == null) {
            return null;
        }
        for (Parameter param : params.getParameter()) {
            if ("patientNHSNumber".equals(param.getName()) && param.getValueIdentifier() != null) {
                return param.getValueIdentifier().getValue();
            }
        }
        return null;
    }

    static String maskNhsNumber(String nhsNumber) {
        if (nhsNumber == null || nhsNumber.length() < 4) {
            return "****";
        }
        return "******" + nhsNumber.substring(nhsNumber.length() - 4);
    }
}
