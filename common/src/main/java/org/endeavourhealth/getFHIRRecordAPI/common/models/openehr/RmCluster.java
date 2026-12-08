package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import java.util.List;

public class RmCluster {
    @Expose @SerializedName("_type") public final String _type = "CLUSTER";
    @Expose @SerializedName("archetype_node_id") public String archetypeNodeId;
    @Expose public RmDvText name;
    @Expose public List<Object> items;

    public RmCluster() {}
}
