package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

public class RmAction {
    @Expose @SerializedName("_type") public final String _type = "ACTION";
    @Expose @SerializedName("archetype_node_id") public String archetypeNodeId;
    @Expose public RmDvCodedText name;
    @Expose public RmArchetypeDetails archetypeDetails;
    @Expose public RmDvCodedText language;
    @Expose public RmDvCodedText encoding;
    @Expose public RmPartySelf subject;
    @Expose public RmPartyIdentified provider;
    @Expose public RmDvDateTime time;
    @Expose public RmItemTree description;
    @Expose @SerializedName("ism_transition") public RmIsmTransition ismTransition;

    public RmAction() {}
}
