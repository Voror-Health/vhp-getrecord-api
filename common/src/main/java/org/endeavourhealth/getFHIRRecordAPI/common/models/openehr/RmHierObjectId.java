package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

public class RmHierObjectId {
    @Expose @SerializedName("_type") public final String _type = "HIER_OBJECT_ID";
    @Expose public String value;

    public RmHierObjectId() {}
    public RmHierObjectId(String value) { this.value = value; }
}
