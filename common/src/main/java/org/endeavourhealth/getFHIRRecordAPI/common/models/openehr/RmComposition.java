package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import java.util.List;

public class RmComposition {
    @Expose @SerializedName("_type") public final String _type = "COMPOSITION";
    @Expose @SerializedName("uid") public RmHierObjectId uid;
    @Expose @SerializedName("archetype_node_id") public String archetypeNodeId = "composition";
    @Expose public RmDvCodedText name;
    @Expose public RmArchetypeDetails archetypeDetails;
    @Expose public RmDvCodedText language;
    @Expose public RmDvCodedText territory;
    @Expose public RmDvCodedText category;
    @Expose public RmPartyIdentified composer;
    @Expose public RmEventContext context;
    @Expose public List<Object> content;

    public RmComposition() {}
}
