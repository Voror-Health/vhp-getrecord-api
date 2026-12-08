package org.endeavourhealth.getFHIRRecordAPI.api.process.r4;

import ca.uhn.fhir.util.FhirTerser;
import org.hl7.fhir.r4.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/**
 * Makes converted R4 resources fit UK Core STU2 (package {@code fhir.r4.ukcore.stu2} 2.0.2). The rules are those in
 * docs/getrecord-fhir-r4.md §5 and the user's decisions in §8: CareConnect profiles and extensions are replaced by their UK
 * Core equivalents, GP registration details become an EpisodeOfCare, and a practitioner's role becomes a
 * PractitionerRole. Anything with no UK Core place is dropped and logged once per kind, never passed through unchanged.
 *
 * <p>The URL and code tables are in {@link UkCoreMappings}, so they can be reviewed in one place.</p>
 */
public final class UkCoreAdapter {

    private static final Logger LOG = LoggerFactory.getLogger(UkCoreAdapter.class);
    private static final Set<String> LOGGED = Collections.synchronizedSet(new HashSet<>());
    private static final FhirTerser TERSER = R4Output.FHIR_R4.newTerser();

    private UkCoreAdapter() {
    }

    /** a whole bundle: every entry adapted, derived resources (EpisodeOfCare, PractitionerRole) appended */
    public static void adapt(Bundle bundle) {
        bundle.getMeta().getProfile().clear(); // UK Core has no Bundle profile
        List<Resource> derived = new ArrayList<>();
        for (Bundle.BundleEntryComponent entry : bundle.getEntry()) {
            if (entry.getResource() != null) {
                derived.addAll(adaptResource(entry.getResource()));
            }
        }
        for (Resource r : derived) {
            bundle.addEntry().setResource(r);
        }
        fullUrlsAndReferences(bundle);
    }

    /**
     * R4 wants every entry of a collection bundle to have a fullUrl, and relative references only make sense with a
     * server base. The resources have UUID ids, so each entry becomes {@code urn:uuid:<id>} and every reference to a
     * resource in the bundle ({@code Patient/<id>}, also the STU3 {@code ReferralRequest/<id>}) points at that.
     * Resources the builders leave without an id (the Lists) are given one.
     */
    static void fullUrlsAndReferences(Bundle bundle) {
        Map<String, Resource> byId = new HashMap<>();
        for (Bundle.BundleEntryComponent entry : bundle.getEntry()) {
            Resource r = entry.getResource();
            if (r == null) {
                continue;
            }
            if (!r.hasIdElement() || r.getIdElement().getIdPart() == null) {
                r.setId(UUID.randomUUID().toString());
            }
            String id = r.getIdElement().getIdPart();
            byId.put(id, r);
            entry.setFullUrl("urn:uuid:" + id);
        }
        Set<String> ids = byId.keySet();
        for (Bundle.BundleEntryComponent entry : bundle.getEntry()) {
            if (entry.getResource() == null) {
                continue;
            }
            for (Reference ref : TERSER.getAllPopulatedChildElementsOfType(entry.getResource(), Reference.class)) {
                if (!ref.hasReference()) {
                    continue;
                }
                String target = ref.getReference();
                String id = target.substring(target.lastIndexOf('/') + 1);
                if (ids.contains(id) && !target.startsWith("urn:")) {
                    ref.setReference("urn:uuid:" + id);
                }
            }
        }
    }

    /** one resource, changed in place; returns the resources derived from it */
    public static List<Resource> adaptResource(Resource resource) {
        List<Resource> derived = new ArrayList<>();
        setProfile(resource);

        if (resource instanceof Patient) {
            patient((Patient) resource, derived);
        } else if (resource instanceof Practitioner) {
            practitioner((Practitioner) resource, derived);
        } else if (resource instanceof Immunization) {
            immunization((Immunization) resource);
        } else if (resource instanceof MedicationStatement) {
            renameExtension((DomainResource) resource, UkCoreMappings.CC_LAST_ISSUE_DATE, UkCoreMappings.UK_LAST_ISSUE_DATE);
        } else if (resource instanceof MedicationRequest) {
            medicationRequest((MedicationRequest) resource);
        } else if (resource instanceof Observation) {
            observation((Observation) resource);
        } else if (resource instanceof FamilyMemberHistory) {
            familyMemberHistory((FamilyMemberHistory) resource);
        }
        if (resource instanceof DomainResource) {
            DomainResource dr = (DomainResource) resource;
            if (dr.hasText() && !dr.getText().hasDiv()) {
                dr.setText(null); // the builders set a status but no div, which R4 rejects
            }
        }

        codingsAndIdentifiers(resource);
        dropUnknownExtensions(resource);
        return derived;
    }

    // ------------------------------------------------------------------ profiles

    private static void setProfile(Resource resource) {
        Meta meta = resource.getMeta();
        meta.getProfile().clear();
        String profile = UkCoreMappings.PROFILES.get(resource.fhirType());
        if (profile != null) {
            meta.addProfile(profile);
        }
        if (meta.isEmpty()) {
            resource.setMeta(null);
        }
    }

    // ------------------------------------------------------------------ Patient

    private static void patient(Patient patient, List<Resource> derived) {
        // ethnic category: same idea, UK Core URL. STU3 sends only a display (no code), so it becomes text
        Extension ethnic = patient.getExtensionByUrl(UkCoreMappings.CC_ETHNIC_CATEGORY);
        if (ethnic != null) {
            ethnic.setUrl(UkCoreMappings.UK_ETHNIC_CATEGORY);
            codeableConceptToTextUnlessCoded(ethnic.getValue());
        }
        // religion: not in UK Core; the core R4 extension. The STU3 coding uses a CareConnect ValueSet URL as its system
        // and a compassV2 code, which no receiver can resolve, so only the text is kept
        Extension religion = patient.getExtensionByUrl(UkCoreMappings.CC_RELIGION);
        if (religion != null) {
            religion.setUrl(UkCoreMappings.R4_RELIGION);
            if (religion.getValue() instanceof CodeableConcept) {
                CodeableConcept cc = (CodeableConcept) religion.getValue();
                String text = cc.hasText() ? cc.getText() : cc.getCodingFirstRep().getDisplay();
                religion.setValue(new CodeableConcept().setText(text));
            }
        }
        // GP registration: no UK Core extension; an EpisodeOfCare instead (decision §8.4)
        Extension registration = patient.getExtensionByUrl(UkCoreMappings.CC_REGISTRATION_DETAILS);
        if (registration != null) {
            patient.getExtension().remove(registration);
            Extension period = registration.getExtensionByUrl("registrationPeriod");
            if (period != null && period.getValue() instanceof Period) {
                derived.add(registrationEpisode(patient, (Period) period.getValue()));
            } else {
                logOnce("registration-no-period", "GP registration details without a period are left out of R4");
            }
        }
    }

    static EpisodeOfCare registrationEpisode(Patient patient, Period period) {
        EpisodeOfCare episode = new EpisodeOfCare();
        episode.setId(UUID.randomUUID().toString());
        boolean ended = period.hasEnd() && period.getEnd().before(new Date());
        episode.setStatus(ended ? EpisodeOfCare.EpisodeOfCareStatus.FINISHED : EpisodeOfCare.EpisodeOfCareStatus.ACTIVE);
        episode.addType()
                .addCoding(new Coding(UkCoreMappings.EPISODE_TYPE_SYSTEM, UkCoreMappings.EPISODE_TYPE_GP_REGISTRATION,
                        "GP registration"))
                .setText("GP registration");
        episode.setPatient(new Reference(reference(patient)));
        if (patient.hasManagingOrganization()) {
            episode.setManagingOrganization(patient.getManagingOrganization().copy());
        }
        episode.setPeriod(period.copy());
        return episode;
    }

    // ------------------------------------------------------------------ Practitioner

    /** the UKCR role extensions become a PractitionerRole (UK Core has no such Practitioner extensions) */
    private static void practitioner(Practitioner practitioner, List<Resource> derived) {
        Extension code = practitioner.getExtensionByUrl(UkCoreMappings.UKCR_ROLE_CODE);
        Extension desc = practitioner.getExtensionByUrl(UkCoreMappings.UKCR_ROLE_DESCRIPTION);
        Extension org = practitioner.getExtensionByUrl(UkCoreMappings.UKCR_ORGANIZATION);
        practitioner.getExtension().removeIf(e -> e == code || e == desc || e == org);
        if (code == null && desc == null && org == null) {
            return;
        }
        PractitionerRole role = new PractitionerRole();
        role.setId(UUID.randomUUID().toString());
        role.getMeta().addProfile(UkCoreMappings.PROFILES.get("PractitionerRole"));
        role.setPractitioner(new Reference(reference(practitioner)));
        CodeableConcept cc = role.addCode();
        if (code != null && code.getValue() != null && !code.getValue().primitiveValue().isBlank()) {
            cc.addCoding().setSystem(UkCoreMappings.SDS_JOB_ROLE_SYSTEM).setCode(code.getValue().primitiveValue())
                    .setDisplay(desc == null ? null : desc.getValue().primitiveValue());
        }
        if (desc != null && desc.getValue() != null) {
            cc.setText(desc.getValue().primitiveValue());
        }
        if (cc.isEmpty()) {
            role.getCode().clear();
        }
        if (org != null && org.getValue() != null && !org.getValue().primitiveValue().isBlank()) {
            role.setOrganization(new Reference().setDisplay(org.getValue().primitiveValue()));
        }
        derived.add(role);
    }

    // ------------------------------------------------------------------ others

    private static void immunization(Immunization immunization) {
        Extension recorded = immunization.getExtensionByUrl(UkCoreMappings.CC_DATE_RECORDED);
        if (recorded != null) {
            immunization.getExtension().remove(recorded);
            if (recorded.getValue() instanceof DateTimeType) {
                immunization.setRecordedElement((DateTimeType) recorded.getValue());
            }
        }
        // the GP's code is a vaccination procedure: CareConnect's extension → UK Core's
        for (Extension e : immunization.getExtension()) {
            if (UkCoreMappings.CC_VACCINATION_PROCEDURE.equals(e.getUrl())) {
                e.setUrl(UkCoreMappings.UK_VACCINATION_PROCEDURE);
            }
        }
    }

    /** R4 requires relationship; the GP record doesn't say who, so "family member" (v3 FAMMEMB) */
    private static void familyMemberHistory(FamilyMemberHistory history) {
        if (!history.hasRelationship()) {
            history.setRelationship(new CodeableConcept().addCoding(
                    new Coding(UkCoreMappings.V3_ROLE_CODE, "FAMMEMB", "family member")));
        }
    }

    /** the quantity-text extension duplicates quantity.unit, which R4 keeps (decision §8.5) */
    private static void medicationRequest(MedicationRequest request) {
        if (request.hasDispenseRequest() && request.getDispenseRequest().hasQuantity()) {
            Quantity q = request.getDispenseRequest().getQuantity();
            Extension text = q.getExtensionByUrl(UkCoreMappings.CC_QUANTITY_TEXT);
            if (text != null) {
                q.getExtension().remove(text);
                if (!q.hasUnit() && text.getValue() != null) {
                    q.setUnit(text.getValue().primitiveValue());
                }
            }
        }
        request.getExtension().removeIf(e -> UkCoreMappings.CC_PRESCRIPTION_TYPE.equals(e.getUrl()) && !e.hasValue());
        // UK Core 2.0.2 requires substitution; the GP record doesn't say, so allowed[x] is marked unknown
        if (!request.hasSubstitution()) {
            BooleanType allowed = new BooleanType();
            allowed.addExtension(UkCoreMappings.DATA_ABSENT_REASON, new CodeType("unknown"));
            request.getSubstitution().setAllowed(allowed);
        }
    }

    private static void observation(Observation observation) {
        // "descriptionDisplay" is a relative URL (not allowed); its text goes to a note
        Extension description = observation.getExtensionByUrl(UkCoreMappings.OBS_DESCRIPTION);
        if (description != null) {
            observation.getExtension().remove(description);
            String text = description.getValue() == null ? null : description.getValue().primitiveValue();
            if (text != null && !text.isBlank()) {
                observation.addNote().setText(text);
            }
        }
        // a reference range bound is a SimpleQuantity: no comparator
        for (Observation.ObservationReferenceRangeComponent range : observation.getReferenceRange()) {
            if (range.hasLow()) {
                range.getLow().setComparator(null);
            }
            if (range.hasHigh()) {
                range.getHigh().setComparator(null);
            }
        }
    }

    private static void renameExtension(DomainResource resource, String from, String to) {
        for (Extension e : resource.getExtension()) {
            if (from.equals(e.getUrl())) {
                e.setUrl(to);
            }
        }
    }

    // ------------------------------------------------------------------ codes, identifiers, units

    private static void codingsAndIdentifiers(Resource resource) {
        for (Coding c : TERSER.getAllPopulatedChildElementsOfType(resource, Coding.class)) {
            String to = c.hasSystem() ? UkCoreMappings.CODE_SYSTEMS.get(c.getSystem()) : null;
            if (to != null) {
                c.setSystem(to);
            }
            if (c.hasCode() && !c.getCode().equals(c.getCode().trim())) {
                c.setCode(c.getCode().trim()); // the List builders send " event-date"
            }
        }
        // a coding with only a system says nothing (the Immunization builder's explanation.reason)
        for (CodeableConcept cc : TERSER.getAllPopulatedChildElementsOfType(resource, CodeableConcept.class)) {
            cc.getCoding().removeIf(c -> !c.hasCode() && !c.hasDisplay());
        }
        for (Identifier id : TERSER.getAllPopulatedChildElementsOfType(resource, Identifier.class)) {
            String to = id.hasSystem() ? UkCoreMappings.IDENTIFIER_SYSTEMS.get(id.getSystem()) : null;
            if (to != null) {
                id.setSystem(to);
            }
        }
        for (Quantity q : TERSER.getAllPopulatedChildElementsOfType(resource, Quantity.class)) {
            ucum(q);
        }
    }

    /**
     * UCUM only when the unit is known UCUM (or maps to it); otherwise the unit stays as text with no system or code. The
     * STU3 output claims UCUM for every free-text GP unit.
     */
    static void ucum(Quantity q) {
        String unit = q.hasUnit() ? q.getUnit() : q.getCode();
        String code = UkCoreMappings.ucumCode(unit);
        if (code != null) {
            q.setSystem(UkCoreMappings.UCUM).setCode(code);
        } else if (q.hasSystem() || q.hasCode()) {
            if (!q.hasUnit()) {
                q.setUnit(q.getCode());
            }
            q.setSystem(null).setCode(null);
        }
    }

    // ------------------------------------------------------------------ extensions left over

    /** CareConnect / UKCR / relative-URL extensions still present after the rules above are dropped and logged */
    private static void dropUnknownExtensions(Resource resource) {
        if (resource instanceof DomainResource) {
            ((DomainResource) resource).getExtension().removeIf(UkCoreAdapter::unmapped);
            ((DomainResource) resource).getModifierExtension().removeIf(UkCoreAdapter::unmapped);
        }
        for (Element e : TERSER.getAllPopulatedChildElementsOfType(resource, Element.class)) {
            e.getExtension().removeIf(UkCoreAdapter::unmapped);
        }
    }

    private static boolean unmapped(Extension e) {
        String url = e.getUrl();
        boolean drop = url == null || !url.contains("://") || url.contains("/STU3/")
                || url.contains("CareConnect") || url.contains("UKCR-")
                // the converter keeps STU3-only data (e.g. MedicationStatement.taken) in version extensions
                || url.startsWith(UkCoreMappings.R3_VERSION_EXTENSION);
        if (drop) {
            logOnce("ext:" + url, "Extension " + url + " has no UK Core equivalent and is left out of R4");
        }
        return drop;
    }

    // ------------------------------------------------------------------ helpers

    private static void codeableConceptToTextUnlessCoded(Type value) {
        if (!(value instanceof CodeableConcept)) {
            return;
        }
        CodeableConcept cc = (CodeableConcept) value;
        String display = null;
        for (Iterator<Coding> it = cc.getCoding().iterator(); it.hasNext(); ) {
            Coding c = it.next();
            if (!c.hasCode()) {
                display = display == null ? c.getDisplay() : display;
                it.remove();
            }
        }
        if (!cc.hasText() && display != null) {
            cc.setText(display);
        }
    }

    static String reference(Resource r) {
        return r.fhirType() + "/" + r.getIdElement().getIdPart();
    }

    private static void logOnce(String key, String message) {
        if (LOGGED.add(key)) {
            LOG.warn(message);
        }
    }
}
