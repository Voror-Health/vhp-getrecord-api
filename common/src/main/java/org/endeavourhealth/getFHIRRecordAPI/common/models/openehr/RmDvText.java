package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

public class RmDvText {
    @Expose @SerializedName("_type") public final String _type = "DV_TEXT";
    @Expose public String value;

    public RmDvText() {}
    public RmDvText(String value) { this.value = value; }
}
