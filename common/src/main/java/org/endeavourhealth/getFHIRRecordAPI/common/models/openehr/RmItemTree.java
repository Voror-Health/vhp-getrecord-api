package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import java.util.List;

public class RmItemTree {
    @Expose @SerializedName("_type") public final String _type = "ITEM_TREE";
    @Expose @SerializedName("archetype_node_id") public String archetypeNodeId = "items";
    @Expose public List<Object> items;

    public RmItemTree() {}
}
