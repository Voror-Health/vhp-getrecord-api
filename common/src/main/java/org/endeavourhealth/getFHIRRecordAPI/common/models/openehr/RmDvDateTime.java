package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

public class RmDvDateTime {
    @Expose @SerializedName("_type") public final String _type = "DV_DATE_TIME";
    @Expose public String value;

    public RmDvDateTime() {}
    public RmDvDateTime(String value) { this.value = value; }
}
