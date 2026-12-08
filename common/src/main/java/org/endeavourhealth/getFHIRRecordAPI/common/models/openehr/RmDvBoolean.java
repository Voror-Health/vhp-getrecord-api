package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

public class RmDvBoolean {
    @Expose @SerializedName("_type") public final String _type = "DV_BOOLEAN";
    @Expose public Boolean value;

    public RmDvBoolean() {}
    public RmDvBoolean(Boolean value) { this.value = value; }
}
