package org.endeavourhealth.getFHIRRecordAPI.api.openehr.builders;

import org.endeavourhealth.getFHIRRecordAPI.common.models.ConditionFull;
import org.endeavourhealth.getFHIRRecordAPI.common.models.openehr.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Arrays;

public class ConditionBuilder {

    private static final Logger LOG = LoggerFactory.getLogger(ConditionBuilder.class);

    public static RmEvaluation build(ConditionFull model) {
        RmEvaluation eval = new RmEvaluation();

        eval.archetypeNodeId = "condition";
        eval.name = DvTypeBuilder.codedText(model.getName(), model.getCode(), DvTypeBuilder.codeSystemToValueSet(model.getCodeURL()));
        eval.language = DvTypeBuilder.language();
        eval.encoding = DvTypeBuilder.encoding();
        eval.subject = DvTypeBuilder.partySelf();
        eval.time = DvTypeBuilder.dateTime(model.getDate());
        eval.data = buildData(model);
        return eval;
    }

    private static RmItemTree buildData(ConditionFull model) {
        RmItemTree itemTree = new RmItemTree();
        itemTree.archetypeNodeId = "items";

        RmElement conditionElement = new RmElement();
        conditionElement.archetypeNodeId = "at0001";
        conditionElement.name = DvTypeBuilder.text("Condition");
        conditionElement.value = DvTypeBuilder.codedText(model.getName(), model.getCode(), DvTypeBuilder.codeSystemToValueSet(model.getCodeURL()));

        RmElement statusElement = new RmElement();
        statusElement.archetypeNodeId = "at0002";
        statusElement.name = DvTypeBuilder.text("Clinical Status");
        statusElement.value = DvTypeBuilder.text(model.getClinicalStatus());

        itemTree.items = Arrays.asList(conditionElement, statusElement);
        return itemTree;
    }
}
