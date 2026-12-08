package org.endeavourhealth.getFHIRRecordAPI.api.openehr.builders;

import org.endeavourhealth.getFHIRRecordAPI.common.models.MedicationStatementFull;
import org.endeavourhealth.getFHIRRecordAPI.common.models.openehr.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Arrays;

public class ActionBuilder {

    private static final Logger LOG = LoggerFactory.getLogger(ActionBuilder.class);

    public static RmAction build(MedicationStatementFull model) {
        RmAction action = new RmAction();

        action.archetypeNodeId = "medication";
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

    private static RmItemTree buildDescription(MedicationStatementFull model) {
        RmItemTree itemTree = new RmItemTree();
        itemTree.archetypeNodeId = "items";

        RmCluster cluster = new RmCluster();
        cluster.archetypeNodeId = "medication_details";
        cluster.name = DvTypeBuilder.text("Medication Details");

        RmElement nameEl = new RmElement();
        nameEl.archetypeNodeId = "at0001";
        nameEl.name = DvTypeBuilder.text("Medication Name");
        nameEl.value = DvTypeBuilder.codedText(model.getName(), model.getCode(), DvTypeBuilder.codeSystemToValueSet(model.getCodeURL()));

        RmElement doseEl = new RmElement();
        doseEl.archetypeNodeId = "at0002";
        doseEl.name = DvTypeBuilder.text("Dose");
        doseEl.value = DvTypeBuilder.text(model.getDose());

        cluster.items = Arrays.asList(nameEl, doseEl);
        itemTree.items = Arrays.asList(cluster);
        return itemTree;
    }

    private static RmIsmTransition buildIsmTransition(MedicationStatementFull model) {
        RmIsmTransition transition = new RmIsmTransition();

        RmDvCodedText state = new RmDvCodedText();
        if (model.getCancellationDate() != null && !model.getCancellationDate().isEmpty()) {
            state.value = "discontinue";
            state.definingCode = new RmDvCodedText.DefiningCode("openehr", "discontinue");
            transition.reason = "Medication cancelled";
        } else {
            state.value = "complete";
            state.definingCode = new RmDvCodedText.DefiningCode("openehr", "complete");
        }
        transition.currentState = state;

        transition.actionUid = DvTypeBuilder.identifier(
            String.valueOf(model.getId()), "medication_id", "compassV2"
        );
        transition.time = DvTypeBuilder.dateTime(model.getDate());

        return transition;
    }
}
