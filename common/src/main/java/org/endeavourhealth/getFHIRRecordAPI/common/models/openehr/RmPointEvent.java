package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

public class RmPointEvent {
    @Expose @SerializedName("_type") public final String _type = "POINT_EVENT";
    @Expose @SerializedName("archetype_node_id") public String archetypeNodeId = "at0040";
    @Expose public RmDvDateTime time;
    @Expose public RmItemTree data;

    public RmPointEvent() {}
}
