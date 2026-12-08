package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

public class RmDvOrdinal {
    @Expose @SerializedName("_type") public final String _type = "DV_ORDINAL";
    @Expose public String value;
    @Expose @SerializedName("defining_code") public RmDvCodedText.DefiningCode definingCode;

    public RmDvOrdinal() {}
}
