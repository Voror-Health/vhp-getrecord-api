package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

public class RmElement {
    @Expose @SerializedName("_type") public final String _type = "ELEMENT";
    @Expose @SerializedName("archetype_node_id") public String archetypeNodeId;
    @Expose public RmDvText name;
    @Expose public Object value;

    public RmElement() {}
}
