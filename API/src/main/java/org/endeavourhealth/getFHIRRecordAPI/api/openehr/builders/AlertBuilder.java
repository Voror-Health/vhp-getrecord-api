package org.endeavourhealth.getFHIRRecordAPI.api.openehr.builders;

import org.endeavourhealth.getFHIRRecordAPI.common.models.AlertFull;
import org.endeavourhealth.getFHIRRecordAPI.common.models.openehr.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Arrays;

public class AlertBuilder {

    private static final Logger LOG = LoggerFactory.getLogger(AlertBuilder.class);

    public static RmCluster build(AlertFull model) {
        RmCluster cluster = new RmCluster();
        cluster.archetypeNodeId = "alert";
        cluster.name = DvTypeBuilder.text("Alert");

        RmElement textEl = new RmElement();
        textEl.archetypeNodeId = "at0001";
        textEl.name = DvTypeBuilder.text("Alert Text");
        textEl.value = DvTypeBuilder.text(model.getFlag_text());

        RmElement activeEl = new RmElement();
        activeEl.archetypeNodeId = "at0002";
        activeEl.name = DvTypeBuilder.text("Active");
        activeEl.value = DvTypeBuilder.booleanVal(model.getIs_active());

        cluster.items = Arrays.asList(textEl, activeEl);
        return cluster;
    }
}
