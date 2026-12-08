package org.endeavourhealth.getFHIRRecordAPI.api.openehr.builders;

import org.endeavourhealth.getFHIRRecordAPI.common.models.EncounterFull;
import org.endeavourhealth.getFHIRRecordAPI.common.models.PatientFull;
import org.endeavourhealth.getFHIRRecordAPI.common.models.openehr.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.*;

public class CompositionBuilder {

    private static final Logger LOG = LoggerFactory.getLogger(CompositionBuilder.class);

    public static RmComposition buildEncounterComposition(
            EncounterFull encounter, PatientFull patient, List<Object> content) {

        RmComposition comp = new RmComposition();
        comp.uid = new RmHierObjectId(UUID.randomUUID().toString());

        comp.name = DvTypeBuilder.codedText(
            encounter.getName() != null ? encounter.getName() : "Clinical Encounter",
            encounter.getCode(),
            DvTypeBuilder.codeSystemToValueSet(encounter.getCodeURL())
        );

        comp.archetypeDetails = new RmArchetypeDetails();
        comp.archetypeDetails.archetypeId = new RmArchetypeDetails.ArchetypeId(
            "openEHR-EHR_COMPOSITION.clinical_encounter.v1"
        );

        comp.language = DvTypeBuilder.language();
        comp.territory = DvTypeBuilder.codedText("GB", "GB", "IANA subtag-registry");
        comp.category = DvTypeBuilder.codedText("event", "event", "openehr");

        comp.composer = buildComposer(encounter);
        comp.context = buildContext(encounter, patient);
        comp.content = content != null ? content : new ArrayList<>();
        return comp;
    }

    public static RmComposition buildPersistentComposition(
            PatientFull patient, String categoryName, List<Object> content) {

        RmComposition comp = new RmComposition();
        comp.uid = new RmHierObjectId(UUID.randomUUID().toString());

        comp.name = DvTypeBuilder.codedText(
            categoryName != null ? categoryName : "Persistent Clinical Record",
            null
        );

        comp.archetypeDetails = new RmArchetypeDetails();
        comp.archetypeDetails.archetypeId = new RmArchetypeDetails.ArchetypeId(
            "openEHR-EHR_COMPOSITION.clinical_record.v1"
        );

        comp.language = DvTypeBuilder.language();
        comp.territory = DvTypeBuilder.codedText("GB", "GB", "IANA subtag-registry");
        comp.category = DvTypeBuilder.codedText("persistent", "persistent", "openehr");

        comp.composer = DvTypeBuilder.partyIdentified("System Generated", "compassV2");
        comp.context = buildPersistentContext(patient);
        comp.content = content != null ? content : new ArrayList<>();
        return comp;
    }

    private static RmPartyIdentified buildComposer(EncounterFull encounter) {
        if (encounter.getPractitionerId() > 0) {
            return DvTypeBuilder.partyIdentified(
                "Practitioner-" + encounter.getPractitionerId(),
                String.valueOf(encounter.getPractitionerId())
            );
        }
        return DvTypeBuilder.partyIdentified("System Generated", "compassV2");
    }

    private static RmEventContext buildContext(EncounterFull encounter, PatientFull patient) {
        RmEventContext context = new RmEventContext();
        context.startTime = DvTypeBuilder.dateTime(encounter.getDate());
        context.endTime = DvTypeBuilder.dateTime(encounter.getEndDate());
        context.setting = DvTypeBuilder.codedText("general_practice", "general_practice", "openehr");
        return context;
    }

    private static RmEventContext buildPersistentContext(PatientFull patient) {
        RmEventContext context = new RmEventContext();
        context.startTime = DvTypeBuilder.dateTime(patient.getDob());
        context.setting = DvTypeBuilder.codedText("general_practice", "general_practice", "openehr");
        return context;
    }
}
