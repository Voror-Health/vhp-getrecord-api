package org.endeavourhealth.getFHIRRecordAPI.api.openehr.builders;

import org.endeavourhealth.getFHIRRecordAPI.common.models.ImmunizationFull;
import org.endeavourhealth.getFHIRRecordAPI.common.models.openehr.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Arrays;

public class ImmunizationBuilder {

    private static final Logger LOG = LoggerFactory.getLogger(ImmunizationBuilder.class);

    public static RmAction build(ImmunizationFull model) {
        RmAction action = new RmAction();

        action.archetypeNodeId = "immunization";
        action.name = DvTypeBuilder.codedText(model.getName(), model.getCode(), DvTypeBuilder.codeSystemToValueSet(model.getCodeURL()));
        action.language = DvTypeBuilder.language();
        action.encoding = DvTypeBuilder.encoding();
        action.subject = DvTypeBuilder.partySelf();
        action.time = DvTypeBuilder.dateTime(model.getClinicalEffectiveDate());

        if (model.getPractitionerID() != null && !model.getPractitionerID().isEmpty()) {
            action.provider = DvTypeBuilder.partyIdentified(
                "Practitioner-" + model.getPractitionerID(),
                model.getPractitionerID()
            );
        }

        action.description = buildDescription(model);
        action.ismTransition = buildIsmTransition(model);
        return action;
    }

    private static RmItemTree buildDescription(ImmunizationFull model) {
        RmItemTree itemTree = new RmItemTree();
        itemTree.archetypeNodeId = "items";

        RmElement element = new RmElement();
        element.archetypeNodeId = "at0001";
        element.name = DvTypeBuilder.text("Vaccine");
        element.value = DvTypeBuilder.codedText(model.getName(), model.getCode(), DvTypeBuilder.codeSystemToValueSet(model.getCodeURL()));

        itemTree.items = Arrays.asList(element);
        return itemTree;
    }

    private static RmIsmTransition buildIsmTransition(ImmunizationFull model) {
        RmIsmTransition transition = new RmIsmTransition();

        RmDvCodedText state = new RmDvCodedText();
        state.value = "complete";
        state.definingCode = new RmDvCodedText.DefiningCode("openehr", "complete");
        transition.currentState = state;

        transition.actionUid = DvTypeBuilder.identifier(
            String.valueOf(model.getId()), "immunization_id", "compassV2"
        );
        transition.time = DvTypeBuilder.dateTime(model.getClinicalEffectiveDate());
        return transition;
    }
}
