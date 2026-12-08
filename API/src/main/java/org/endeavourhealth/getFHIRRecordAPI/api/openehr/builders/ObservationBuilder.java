package org.endeavourhealth.getFHIRRecordAPI.api.openehr.builders;

import org.endeavourhealth.getFHIRRecordAPI.common.models.ObservationFull;
import org.endeavourhealth.getFHIRRecordAPI.common.models.openehr.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Arrays;

public class ObservationBuilder {

    private static final Logger LOG = LoggerFactory.getLogger(ObservationBuilder.class);

    public static RmObservation build(ObservationFull model) {
        RmObservation obs = new RmObservation();

        obs.archetypeNodeId = "observation_" + model.getCategory();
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

    private static RmHistory buildHistory(ObservationFull model) {
        RmHistory history = new RmHistory();
        history.origin = DvTypeBuilder.dateTime(model.getDate());

        RmPointEvent event = new RmPointEvent();
        event.time = DvTypeBuilder.dateTime(model.getDate());
        event.data = buildItemTree(model);
        history.events = Arrays.asList(event);
        return history;
    }

    private static RmItemTree buildItemTree(ObservationFull model) {
        RmItemTree itemTree = new RmItemTree();
        itemTree.archetypeNodeId = "items";

        RmElement element = new RmElement();
        String code = model.getCode() != null ? model.getCode() : "";
        element.archetypeNodeId = "at00" + Math.abs(code.hashCode() % 9000 + 1000);
        element.name = DvTypeBuilder.text(model.getName());

        if (model.getResultValue() != 0.0 && model.getResultValueUnits() != null) {
            element.value = DvTypeBuilder.quantity(model.getResultValue(), model.getResultValueUnits());
        } else if (model.getDescription() != null && !model.getDescription().isEmpty()) {
            element.value = DvTypeBuilder.text(model.getDescription());
        } else {
            element.value = DvTypeBuilder.text(model.getName());
        }

        itemTree.items = Arrays.asList(element);
        return itemTree;
    }
}
