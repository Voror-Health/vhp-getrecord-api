package org.endeavourhealth.getFHIRRecordAPI.api.endpoints;

import ca.uhn.fhir.parser.DataFormatException;
import com.google.gson.JsonParseException;
import jakarta.ws.rs.core.Response;
import org.endeavourhealth.getFHIRRecordAPI.api.models.Params;
import org.hl7.fhir.dstu3.model.Bundle;
import org.hl7.fhir.dstu3.model.OperationOutcome;
import org.hl7.fhir.dstu3.model.OperationOutcome.IssueType;
import org.hl7.fhir.dstu3.model.Patient;
import org.junit.jupiter.api.Test;

import static org.endeavourhealth.getFHIRRecordAPI.api.endpoints.CareRecordEndpoint.*;
import static org.junit.jupiter.api.Assertions.*;

class CareRecordEndpointTest {

    static final String JSON_REQUEST = """
            {"resourceType":"Parameters","parameter":[
              {"name":"patientNHSNumber","valueIdentifier":{"system":"https://fhir.hl7.org.uk/Id/nhs-number","value":"9434765919"}},
              {"name":"demographicsOnly","part":[{"name":"includeDemographicsOnly","valueBoolean":true}]}]}
            """;

    static final String XML_REQUEST = """
            <Parameters xmlns="http://hl7.org/fhir">
              <parameter>
                <name value="patientNHSNumber"/>
                <valueIdentifier><system value="https://fhir.hl7.org.uk/Id/nhs-number"/><value value="9434765919"/></valueIdentifier>
              </parameter>
              <parameter>
                <name value="demographicsOnly"/>
                <part><name value="includeDemographicsOnly"/><valueBoolean value="true"/></part>
              </parameter>
            </Parameters>
            """;

    @Test
    void jsonAndXmlRequestsGiveTheSameParams() {
        Params fromJson = readParams(JSON_REQUEST, FhirFormat.JSON);
        Params fromXml = readParams(XML_REQUEST, FhirFormat.FHIR_XML);
        for (Params p : new Params[]{fromJson, fromXml}) {
            assertEquals("9434765919", extractNhsNumber(p));
            assertEquals(2, p.getParameter().size());
            assertEquals("demographicsOnly", p.getParameter().get(1).getName());
            assertTrue(p.getParameter().get(1).getPart().get(0).getValueBoolean());
        }
        assertEquals("9434765919", extractNhsNumber(readParams(JSON_REQUEST, FhirFormat.FHIR_JSON)));
    }

    @Test
    void emptyAndBrokenBodies() {
        assertNull(readParams("", FhirFormat.JSON));
        assertNull(readParams("  ", FhirFormat.FHIR_XML));
        assertThrows(JsonParseException.class, () -> readParams("{not json", FhirFormat.JSON));
        assertThrows(DataFormatException.class, () -> readParams("<nope", FhirFormat.FHIR_XML));
        assertThrows(DataFormatException.class, () -> readParams("<Patient xmlns=\"http://hl7.org/fhir\"/>", FhirFormat.XML),
                "XML must be a Parameters resource");
    }

    @Test
    void operationOutcomeIsValidFhirInBothFormats() {
        OperationOutcome json = FHIR.newJsonParser().parseResource(OperationOutcome.class,
                encodeOutcome(FhirFormat.FHIR_JSON, IssueType.INVALID, "NHS number validation failed: bad"));
        OperationOutcome xml = FHIR.newXmlParser().parseResource(OperationOutcome.class,
                encodeOutcome(FhirFormat.FHIR_XML, IssueType.NOTFOUND, "Patient not found"));
        assertEquals(IssueType.INVALID, json.getIssueFirstRep().getCode(), "issue.code is set (the original left it out)");
        assertEquals(OperationOutcome.IssueSeverity.ERROR, json.getIssueFirstRep().getSeverity());
        assertEquals("NHS number validation failed: bad", json.getIssueFirstRep().getDiagnostics());
        assertEquals("NHS number validation failed: bad", json.getIssueFirstRep().getDetails().getText());
        assertEquals(IssueType.NOTFOUND, xml.getIssueFirstRep().getCode());
    }

    @Test
    void bundleIsReturnedInTheNegotiatedFormat() {
        Bundle b = new Bundle().setType(Bundle.BundleType.COLLECTION);
        b.addEntry().setResource(new Patient().addName(new org.hl7.fhir.dstu3.model.HumanName().setFamily("O'Brien/Smith")));

        Response json = bundle(b, FhirFormat.JSON);
        assertEquals(200, json.getStatus());
        assertEquals("application/json;charset=UTF-8", json.getMediaType().toString());
        String body = (String) json.getEntity();
        assertTrue(body.startsWith("{\"resourceType\":\"Bundle\""), "compact, FHIR element order: " + body);
        assertEquals("O'Brien/Smith", ((Patient) FHIR.newJsonParser().parseResource(Bundle.class, body)
                .getEntryFirstRep().getResource()).getNameFirstRep().getFamily());
        assertEquals("application/fhir+json;charset=UTF-8", bundle(b, FhirFormat.FHIR_JSON).getMediaType().toString());

        Response xml = bundle(b, FhirFormat.FHIR_XML);
        assertEquals("application/fhir+xml;charset=UTF-8", xml.getMediaType().toString());
        Bundle back = FHIR.newXmlParser().parseResource(Bundle.class, (String) xml.getEntity());
        assertEquals(Bundle.BundleType.COLLECTION, back.getType());
        assertEquals("O'Brien/Smith", ((Patient) back.getEntryFirstRep().getResource()).getNameFirstRep().getFamily());
    }

    @Test
    void r4BundleAndOutcome() {
        Bundle b = new Bundle().setType(Bundle.BundleType.COLLECTION);
        b.getMeta().addProfile("https://fhir.hl7.org.uk/STU3/StructureDefinition/CareConnect-StructuredRecord-Bundle-1");
        Patient p = new Patient();
        p.setId("4f1c2d3e-0000-4000-8000-000000000001");
        p.getMeta().addProfile("https://fhir.hl7.org.uk/STU3/StructureDefinition/CareConnect-Patient-1");
        b.addEntry().setResource(p);

        Response r4 = bundle(b, new FhirFormat.Choice(FhirFormat.FHIR_JSON, FhirFormat.Version.R4));
        // Jersey lower-cases parameter names (they are case-insensitive)
        assertEquals("application/fhir+json", r4.getMediaType().getType() + "/" + r4.getMediaType().getSubtype());
        assertEquals("4.0", r4.getMediaType().getParameters().get("fhirversion"));
        org.hl7.fhir.r4.model.Bundle back = org.endeavourhealth.getFHIRRecordAPI.api.process.r4.R4Output.FHIR_R4
                .newJsonParser().parseResource(org.hl7.fhir.r4.model.Bundle.class, (String) r4.getEntity());
        assertFalse(back.getMeta().hasProfile(), "UK Core has no Bundle profile");
        assertEquals("urn:uuid:4f1c2d3e-0000-4000-8000-000000000001", back.getEntryFirstRep().getFullUrl());
        assertEquals("https://fhir.hl7.org.uk/StructureDefinition/UKCore-Patient",
                back.getEntryFirstRep().getResource().getMeta().getProfile().get(0).getValue());
        assertTrue(b.getMeta().hasProfile(), "the STU3 bundle is not changed");

        String oo = encodeOutcome(new FhirFormat.Choice(FhirFormat.FHIR_XML, FhirFormat.Version.R4),
                IssueType.NOTFOUND, "Patient not found");
        org.hl7.fhir.r4.model.OperationOutcome parsed = org.endeavourhealth.getFHIRRecordAPI.api.process.r4.R4Output.FHIR_R4
                .newXmlParser().parseResource(org.hl7.fhir.r4.model.OperationOutcome.class, oo);
        assertEquals(org.hl7.fhir.r4.model.OperationOutcome.IssueType.NOTFOUND, parsed.getIssueFirstRep().getCode());
    }
}
