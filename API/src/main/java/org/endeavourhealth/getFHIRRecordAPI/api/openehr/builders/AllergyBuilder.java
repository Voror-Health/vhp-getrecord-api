package org.endeavourhealth.getFHIRRecordAPI.api.openehr.builders;

import org.endeavourhealth.getFHIRRecordAPI.common.models.AllergyFull;
import org.endeavourhealth.getFHIRRecordAPI.common.models.openehr.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Arrays;

public class AllergyBuilder {

    private static final Logger LOG = LoggerFactory.getLogger(AllergyBuilder.class);

    public static RmEvaluation build(AllergyFull model) {
        RmEvaluation eval = new RmEvaluation();

        eval.archetypeNodeId = "allergy";
        eval.name = DvTypeBuilder.codedText(model.getName(), model.getCode(), DvTypeBuilder.codeSystemToValueSet(model.getCodeURL()));
        eval.language = DvTypeBuilder.language();
        eval.encoding = DvTypeBuilder.encoding();
        eval.subject = DvTypeBuilder.partySelf();
        eval.time = DvTypeBuilder.dateTime(model.getDate());

        if (model.getPractitionerId() > 0) {
            eval.provider = DvTypeBuilder.partyIdentified(
                "Practitioner-" + model.getPractitionerId(),
                String.valueOf(model.getPractitionerId())
            );
        }

        eval.data = buildData(model);
        return eval;
    }

    private static RmItemTree buildData(AllergyFull model) {
        RmItemTree itemTree = new RmItemTree();
        itemTree.archetypeNodeId = "items";

        RmElement substance = new RmElement();
        substance.archetypeNodeId = "at0001";
        substance.name = DvTypeBuilder.text("Substance");
        substance.value = DvTypeBuilder.codedText(model.getName(), model.getCode(), DvTypeBuilder.codeSystemToValueSet(model.getCodeURL()));

        RmElement status = new RmElement();
        status.archetypeNodeId = "at0002";
        status.name = DvTypeBuilder.text("Status");
        status.value = DvTypeBuilder.text(model.getStatus());

        itemTree.items = Arrays.asList(substance, status);
        return itemTree;
    }
}
