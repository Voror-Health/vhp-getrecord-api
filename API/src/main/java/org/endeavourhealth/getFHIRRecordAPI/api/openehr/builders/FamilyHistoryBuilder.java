package org.endeavourhealth.getFHIRRecordAPI.api.openehr.builders;

import org.endeavourhealth.getFHIRRecordAPI.common.models.FamilyMemberHistoryFull;
import org.endeavourhealth.getFHIRRecordAPI.common.models.openehr.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Arrays;

public class FamilyHistoryBuilder {

    private static final Logger LOG = LoggerFactory.getLogger(FamilyHistoryBuilder.class);

    public static RmObservation build(FamilyMemberHistoryFull model) {
        RmObservation obs = new RmObservation();

        obs.archetypeNodeId = "family_history";
        obs.name = DvTypeBuilder.codedText(model.getName(), model.getCode(), DvTypeBuilder.codeSystemToValueSet(model.getCodeURL()));
        obs.language = DvTypeBuilder.language();
        obs.encoding = DvTypeBuilder.encoding();
        obs.subject = DvTypeBuilder.partySelf();

        if (model.getPractitionerId() > 0) {
            obs.provider = DvTypeBuilder.partyIdentified(
                "Practitioner-" + model.getPractitionerId(),
                String.valueOf(model.getPractitionerId())
            );
        }

        obs.data = buildHistory(model);
        return obs;
    }

    private static RmHistory buildHistory(FamilyMemberHistoryFull model) {
        RmHistory history = new RmHistory();
        history.origin = DvTypeBuilder.dateTime(model.getDate());

        RmPointEvent event = new RmPointEvent();
        event.time = DvTypeBuilder.dateTime(model.getDate());
        event.data = buildItemTree(model);
        history.events = Arrays.asList(event);
        return history;
    }

    private static RmItemTree buildItemTree(FamilyMemberHistoryFull model) {
        RmItemTree itemTree = new RmItemTree();
        itemTree.archetypeNodeId = "items";

        RmElement element = new RmElement();
        element.archetypeNodeId = "at0001";
        element.name = DvTypeBuilder.text("Condition");
        element.value = DvTypeBuilder.codedText(model.getName(), model.getCode(), DvTypeBuilder.codeSystemToValueSet(model.getCodeURL()));

        itemTree.items = Arrays.asList(element);
        return itemTree;
    }
}
