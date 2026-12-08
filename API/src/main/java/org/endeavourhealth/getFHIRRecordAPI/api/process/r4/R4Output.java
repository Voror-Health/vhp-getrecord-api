package org.endeavourhealth.getFHIRRecordAPI.api.process.r4;

import ca.uhn.fhir.context.FhirContext;
import org.hl7.fhir.convertors.factory.VersionConvertorFactory_30_40;
import org.hl7.fhir.r4.model.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * FHIR R4 output (docs/getrecord-fhir-r4.md step 3, 2026-12-08): the STU3 output, converted with HL7's version converter,
 * then made to fit UK Core by {@link UkCoreAdapter}. The STU3 builders stay the single source of truth.
 */
public final class R4Output {

    public static final FhirContext FHIR_R4 = FhirContext.forR4();
    private static final FhirContext FHIR_STU3 = FhirContext.forDstu3();

    private R4Output() {
    }

    /**
     * The R4 / UK Core form of an STU3 bundle. The STU3 bundle is not changed. It is first written out and read back as
     * STU3 JSON, as STU3 callers receive it, so that references made from in-memory resources ({@code new Reference(resource)})
     * become the reference strings that the converter copies.
     */
    public static Bundle toR4(org.hl7.fhir.dstu3.model.Bundle stu3) {
        org.hl7.fhir.dstu3.model.Bundle wire = roundTrip(stu3);
        // HL7's converter refuses ReferralRequest (R4 folded it into ServiceRequest): take them out, convert them here
        Map<Integer, ServiceRequest> referrals = new HashMap<>();
        for (int i = 0; i < wire.getEntry().size(); i++) {
            if (wire.getEntry().get(i).getResource() instanceof org.hl7.fhir.dstu3.model.ReferralRequest) {
                referrals.put(i, serviceRequest((org.hl7.fhir.dstu3.model.ReferralRequest) wire.getEntry().get(i).getResource()));
                wire.getEntry().get(i).setResource(new org.hl7.fhir.dstu3.model.Basic()); // placeholder, keeps the order
            }
        }
        Bundle r4 = (Bundle) VersionConvertorFactory_30_40.convertResource(wire);
        referrals.forEach((i, sr) -> r4.getEntry().get(i).setResource(sr));
        UkCoreAdapter.adapt(r4);
        return r4;
    }

    /**
     * One resource (tests): the R4 / UK Core form, followed by any resource the adapter derived from it (an
     * EpisodeOfCare for a GP registration, a PractitionerRole for a practitioner's role).
     */
    public static List<Resource> toR4(org.hl7.fhir.dstu3.model.Resource stu3) {
        org.hl7.fhir.dstu3.model.Resource wire = roundTrip(stu3);
        Resource r4 = wire instanceof org.hl7.fhir.dstu3.model.ReferralRequest
                ? serviceRequest((org.hl7.fhir.dstu3.model.ReferralRequest) wire)
                : VersionConvertorFactory_30_40.convertResource(wire);
        List<Resource> out = new ArrayList<>();
        out.add(r4);
        out.addAll(UkCoreAdapter.adaptResource(r4));
        return out;
    }

    /**
     * STU3 ReferralRequest → R4 ServiceRequest, for the elements FhirApi and the ReferralRequest builder set: identifier,
     * status, intent, authoredOn, subject, requester, recipient (→ performer), specialty (→ performerType), serviceRequested
     * (→ code, the first one; the rest → orderDetail) and reasonCode.
     */
    static ServiceRequest serviceRequest(org.hl7.fhir.dstu3.model.ReferralRequest rr) {
        ServiceRequest sr = new ServiceRequest();
        if (rr.hasIdElement()) {
            sr.setId(rr.getIdElement().getIdPart());
        }
        for (org.hl7.fhir.dstu3.model.Identifier id : rr.getIdentifier()) {
            sr.addIdentifier((Identifier) convert(id));
        }
        if (rr.hasStatus()) {
            sr.setStatus(ServiceRequest.ServiceRequestStatus.fromCode(rr.getStatus().toCode()));
        } else {
            sr.setStatus(ServiceRequest.ServiceRequestStatus.UNKNOWN); // required in R4
        }
        sr.setIntent(rr.hasIntent()
                ? ServiceRequest.ServiceRequestIntent.fromCode(rr.getIntent().toCode())
                : ServiceRequest.ServiceRequestIntent.ORDER); // required in R4; FhirApi always sends "order"
        if (rr.hasAuthoredOn()) {
            sr.setAuthoredOnElement((DateTimeType) convert(rr.getAuthoredOnElement()));
        }
        if (rr.hasSubject()) {
            sr.setSubject((Reference) convert(rr.getSubject()));
        }
        if (rr.hasRequester() && rr.getRequester().hasAgent()) {
            sr.setRequester((Reference) convert(rr.getRequester().getAgent()));
        }
        for (org.hl7.fhir.dstu3.model.Reference r : rr.getRecipient()) {
            sr.addPerformer((Reference) convert(r));
        }
        if (rr.hasSpecialty()) {
            sr.setPerformerType((CodeableConcept) convert(rr.getSpecialty()));
        }
        for (int i = 0; i < rr.getServiceRequested().size(); i++) {
            CodeableConcept cc = (CodeableConcept) convert(rr.getServiceRequested().get(i));
            if (i == 0) {
                sr.setCode(cc);
            } else {
                sr.addOrderDetail(cc);
            }
        }
        for (org.hl7.fhir.dstu3.model.CodeableConcept cc : rr.getReasonCode()) {
            sr.addReasonCode((CodeableConcept) convert(cc));
        }
        return sr;
    }

    private static Type convert(org.hl7.fhir.dstu3.model.Type stu3) {
        return VersionConvertorFactory_30_40.convertType(stu3);
    }

    @SuppressWarnings("unchecked")
    private static <T extends org.hl7.fhir.dstu3.model.Resource> T roundTrip(T stu3) {
        String json = FHIR_STU3.newJsonParser().encodeResourceToString(stu3);
        return (T) FHIR_STU3.newJsonParser().parseResource(stu3.getClass(), json);
    }
}
