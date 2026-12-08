package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

public class RmPartySelf {
    @Expose @SerializedName("_type") public final String _type = "PARTY_SELF";

    public RmPartySelf() {}
}
