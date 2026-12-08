package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

public class RmDvIdentifier {
    @Expose @SerializedName("_type") public final String _type = "DV_IDENTIFIER";
    @Expose public String identifier;
    @Expose public String type;
    @Expose public String issuer;

    public RmDvIdentifier() {}
}
