package org.endeavourhealth.getFHIRRecordAPI.api.endpoints;

import org.junit.jupiter.api.Test;

import org.endeavourhealth.getFHIRRecordAPI.api.endpoints.FhirFormat.Choice;
import org.endeavourhealth.getFHIRRecordAPI.api.endpoints.FhirFormat.Version;

import static org.endeavourhealth.getFHIRRecordAPI.api.endpoints.FhirFormat.*;
import static org.junit.jupiter.api.Assertions.*;

class FhirFormatTest {

    @Test
    void responseDefaultsToPlainJsonAsBefore() {
        assertEquals(JSON, forResponse(null, null));
        assertEquals(JSON, forResponse("", ""));
        assertEquals(JSON, forResponse(null, "*/*"));
        assertEquals(JSON, forResponse(null, "application/*"));
        assertEquals(JSON, forResponse(null, "application/json"));
    }

    @Test
    void acceptPicksTheFhirTypes() {
        assertEquals(FHIR_JSON, forResponse(null, "application/fhir+json"));
        assertEquals(FHIR_JSON, forResponse(null, "application/json+fhir"));
        assertEquals(FHIR_XML, forResponse(null, "application/fhir+xml"));
        assertEquals(XML, forResponse(null, "application/xml"));
        assertEquals(XML, forResponse(null, "text/xml"));
        assertEquals(FHIR_JSON, forResponse(null, "Application/FHIR+JSON; charset=utf-8"));
    }

    @Test
    void acceptHonoursQualityAndOrder() {
        assertEquals(FHIR_XML, forResponse(null, "application/fhir+json;q=0.5, application/fhir+xml"));
        assertEquals(FHIR_JSON, forResponse(null, "application/fhir+json, application/fhir+xml"));
        assertEquals(FHIR_XML, forResponse(null, "text/html, application/fhir+xml;q=0.9, */*;q=0.1"));
        assertEquals(JSON, forResponse(null, "text/html, */*;q=0.1"), "a browser's Accept still gets JSON");
        assertNull(forResponse(null, "application/fhir+json;q=0"));
        assertNull(forResponse(null, "text/html"));
    }

    @Test
    void stu3IsTheDefaultAndR4IsServedOnRequest() {
        assertEquals(new Choice(FHIR_JSON, Version.STU3), forResponse(null, "application/fhir+json", null));
        assertEquals(new Choice(FHIR_JSON, Version.STU3), forResponse(null, "application/fhir+json; fhirVersion=3.0", null));
        assertEquals(new Choice(FHIR_JSON, Version.R4), forResponse(null, "application/fhir+json; fhirVersion=4.0", null));
        assertEquals(new Choice(FHIR_JSON, Version.R4), forResponse(null, "application/fhir+json; fhirVersion=\"4.0.1\"", null));
        assertEquals(new Choice(FHIR_XML, Version.R4), forResponse("application/fhir+xml;fhirVersion=4.0", null, null));
        assertNull(forResponse(null, "application/fhir+json; fhirVersion=5.0", null), "R5 is not served");
        assertEquals(new Choice(FHIR_XML, Version.STU3),
                forResponse(null, "application/fhir+json; fhirVersion=5.0, application/fhir+xml", null),
                "falls through to a type that can be served");
    }

    @Test
    void theR4PathServesR4Only() {
        assertEquals(new Choice(JSON, Version.R4), forResponse(null, null, Version.R4));
        assertEquals(new Choice(FHIR_JSON, Version.R4), forResponse(null, "application/fhir+json", Version.R4));
        assertEquals(new Choice(FHIR_XML, Version.R4), forResponse("xml", null, Version.R4));
        assertNull(forResponse(null, "application/fhir+json; fhirVersion=3.0", Version.R4), "conflicting version");
        assertEquals(new Choice(FHIR_XML, Version.R4),
                forResponse(null, "application/fhir+json; fhirVersion=3.0, application/fhir+xml", Version.R4));
        assertEquals(new Choice(JSON, Version.R4), forRequest(null, Version.R4));
        assertEquals(new Choice(FHIR_XML, Version.R4), forRequest("application/fhir+xml", Version.R4));
        assertNull(forRequest("application/fhir+json; fhirVersion=3.0", Version.R4));
    }

    @Test
    void r4ContentTypeNamesTheVersion() {
        assertEquals("application/fhir+json;fhirVersion=4.0;charset=UTF-8", new Choice(FHIR_JSON, Version.R4).contentType());
        assertEquals("application/fhir+json;charset=UTF-8", new Choice(FHIR_JSON, Version.STU3).contentType());
    }

    @Test
    void formatParameterWinsOverAccept() {
        assertEquals(FHIR_XML, forResponse("xml", "application/fhir+json"));
        assertEquals(FHIR_JSON, forResponse("json", "application/fhir+xml"));
        assertEquals(FHIR_JSON, forResponse("application/fhir+json", null));
        assertEquals(FHIR_XML, forResponse("application/fhir xml", null), "an unencoded '+' in a query string");
        assertEquals(XML, forResponse("text/xml", null));
        assertEquals(JSON, forResponse("application/json", "application/fhir+xml"));
        assertNull(forResponse("turtle", null));
        assertNull(forResponse("text/html", "application/json"), "a bad _format is not rescued by Accept");
    }

    @Test
    void requestFormats() {
        assertEquals(JSON, forRequest(null), "no Content-Type: JSON, as before");
        assertEquals(JSON, forRequest("application/json"));
        assertEquals(JSON, forRequest("application/json; charset=UTF-8"));
        assertEquals(FHIR_JSON, forRequest("application/fhir+json"));
        assertEquals(FHIR_XML, forRequest("application/fhir+xml"));
        assertEquals(XML, forRequest("text/xml; charset=utf-8"));
        assertNull(forRequest("text/plain"));
        assertNull(forRequest("application/x-www-form-urlencoded"));
        assertNull(forRequest("application/fhir+json; fhirVersion=4.0"), "the STU3-only form");
        assertEquals(new Choice(FHIR_JSON, Version.R4), forRequest("application/fhir+json; fhirVersion=4.0", null));
        assertNull(forRequest("application/fhir+json; fhirVersion=5.0", null));
    }

    @Test
    void contentTypeCarriesTheCharset() {
        assertEquals("application/fhir+json;charset=UTF-8", FHIR_JSON.contentType());
        assertTrue(JSON.isJson() && FHIR_JSON.isJson() && !XML.isJson() && !FHIR_XML.isJson());
    }
}
