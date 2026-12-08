package org.endeavourhealth.getFHIRRecordAPI.api.openehr.builders;

import org.endeavourhealth.getFHIRRecordAPI.common.models.ProcedureFull;
import org.endeavourhealth.getFHIRRecordAPI.common.models.openehr.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Arrays;

public class ProcedureBuilder {

    private static final Logger LOG = LoggerFactory.getLogger(ProcedureBuilder.class);

    public static RmAction build(ProcedureFull model) {
        RmAction action = new RmAction();

        action.archetypeNodeId = "procedure";
        action.name = DvTypeBuilder.codedText(model.getName(), model.getCode(), DvTypeBuilder.codeSystemToValueSet(model.getCodeURL()));
        action.language = DvTypeBuilder.language();
        action.encoding = DvTypeBuilder.encoding();
        action.subject = DvTypeBuilder.partySelf();
        action.time = DvTypeBuilder.dateTime(model.getDate());

        if (model.getPractitionerId() > 0) {
            action.provider = DvTypeBuilder.partyIdentified(
                "Practitioner-" + model.getPractitionerId(),
                String.valueOf(model.getPractitionerId())
            );
        }

        action.description = buildDescription(model);
        action.ismTransition = buildIsmTransition(model);
        return action;
    }

    private static RmItemTree buildDescription(ProcedureFull model) {
        RmItemTree itemTree = new RmItemTree();
        itemTree.archetypeNodeId = "items";

        RmElement element = new RmElement();
        element.archetypeNodeId = "at0001";
        element.name = DvTypeBuilder.text("Procedure");
        element.value = DvTypeBuilder.codedText(model.getName(), model.getCode(), DvTypeBuilder.codeSystemToValueSet(model.getCodeURL()));

        itemTree.items = Arrays.asList(element);
        return itemTree;
    }

    private static RmIsmTransition buildIsmTransition(ProcedureFull model) {
        RmIsmTransition transition = new RmIsmTransition();

        RmDvCodedText state = new RmDvCodedText();
        state.value = "complete";
        state.definingCode = new RmDvCodedText.DefiningCode("openehr", "complete");
        transition.currentState = state;

        transition.actionUid = DvTypeBuilder.identifier(
            model.getId(), "procedure_id", "compassV2"
        );
        transition.time = DvTypeBuilder.dateTime(model.getDate());
        return transition;
    }
}
