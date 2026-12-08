package org.endeavourhealth.getFHIRRecordAPI.api.endpoints;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import org.endeavourhealth.getFHIRRecordAPI.api.endpoints.FhirFormat.Version;

/**
 * {@code POST /R4/patient/$getstructuredrecord}: the same operation, always FHIR R4 / UK Core (docs/getrecord-fhir-r4.md
 * §2 and §8.8), for clients that configure one base URL per FHIR version and can't send {@code fhirVersion}. A
 * conflicting {@code fhirVersion} is a 406. The role and access filters cover it like every other path (mapped to /*).
 */
@Path("R4/patient")
public class R4CareRecordEndpoint {

    @POST
    @Path("/$getstructuredrecord")
    public Response postFhir(@Context HttpServletRequest httpServletRequest,
                             @QueryParam("_format") String formatParam,
                             @HeaderParam(HttpHeaders.ACCEPT) String accept,
                             @HeaderParam(HttpHeaders.CONTENT_TYPE) String contentType) {
        return CareRecordEndpoint.handle(httpServletRequest, formatParam, accept, contentType, Version.R4);
    }
}
