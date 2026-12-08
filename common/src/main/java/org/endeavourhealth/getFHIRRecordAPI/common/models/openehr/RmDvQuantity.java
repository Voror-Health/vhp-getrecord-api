package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

public class RmDvQuantity {
    @Expose @SerializedName("_type") public final String _type = "DV_QUANTITY";
    @Expose public Double magnitude;
    @Expose public String units;

    public RmDvQuantity() {}
    public RmDvQuantity(Double magnitude, String units) {
        this.magnitude = magnitude;
        this.units = units;
    }
}
