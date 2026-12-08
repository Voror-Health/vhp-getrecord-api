package org.endeavourhealth.getFHIRRecordAPI.api.openehr.builders;

import org.endeavourhealth.getFHIRRecordAPI.common.models.ReferralRequestFull;
import org.endeavourhealth.getFHIRRecordAPI.common.models.openehr.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Arrays;

public class ReferralBuilder {

    private static final Logger LOG = LoggerFactory.getLogger(ReferralBuilder.class);

    public static RmAction build(ReferralRequestFull model) {
        RmAction action = new RmAction();

        action.archetypeNodeId = "referral";
        action.name = DvTypeBuilder.codedText(model.getTypeDisplay(), model.getTypeCode(), DvTypeBuilder.codeSystemToValueSet(model.getCodeURL()));
        action.language = DvTypeBuilder.language();
        action.encoding = DvTypeBuilder.encoding();
        action.subject = DvTypeBuilder.partySelf();
        action.time = DvTypeBuilder.dateTime(model.getClinicalEffectiveDate());

        if (model.getPractitionerId() != null && !model.getPractitionerId().isEmpty()) {
            action.provider = DvTypeBuilder.partyIdentified(
                "Practitioner-" + model.getPractitionerId(),
                model.getPractitionerId()
            );
        }

        action.description = buildDescription(model);
        action.ismTransition = buildIsmTransition(model);
        return action;
    }

    private static RmItemTree buildDescription(ReferralRequestFull model) {
        RmItemTree itemTree = new RmItemTree();
        itemTree.archetypeNodeId = "items";

        RmCluster cluster = new RmCluster();
        cluster.archetypeNodeId = "referral_details";
        cluster.name = DvTypeBuilder.text("Referral Details");

        RmElement typeEl = new RmElement();
        typeEl.archetypeNodeId = "at0001";
        typeEl.name = DvTypeBuilder.text("Type");
        typeEl.value = DvTypeBuilder.codedText(model.getTypeDisplay(), model.getTypeCode(), DvTypeBuilder.codeSystemToValueSet(model.getCodeURL()));

        RmElement priorityEl = new RmElement();
        priorityEl.archetypeNodeId = "at0002";
        priorityEl.name = DvTypeBuilder.text("Priority");
        priorityEl.value = DvTypeBuilder.text(model.getPriority());

        RmElement specialtyEl = new RmElement();
        specialtyEl.archetypeNodeId = "at0003";
        specialtyEl.name = DvTypeBuilder.text("Specialty");
        specialtyEl.value = DvTypeBuilder.codedText(model.getSpecialityName(), model.getSpecialityCode(), DvTypeBuilder.codeSystemToValueSet(model.getSpecialityCodeURL()));

        cluster.items = Arrays.asList(typeEl, priorityEl, specialtyEl);
        itemTree.items = Arrays.asList(cluster);
        return itemTree;
    }

    private static RmIsmTransition buildIsmTransition(ReferralRequestFull model) {
        RmIsmTransition transition = new RmIsmTransition();

        RmDvCodedText state = new RmDvCodedText();
        if (model.getEndDate() != null && !model.getEndDate().isEmpty()) {
            state.value = "complete";
            state.definingCode = new RmDvCodedText.DefiningCode("openehr", "complete");
        } else {
            state.value = "active";
            state.definingCode = new RmDvCodedText.DefiningCode("openehr", "active");
        }
        transition.currentState = state;

        transition.actionUid = DvTypeBuilder.identifier(
            model.getId(), "referral_id", "compassV2"
        );
        transition.time = DvTypeBuilder.dateTime(model.getClinicalEffectiveDate());
        return transition;
    }
}
