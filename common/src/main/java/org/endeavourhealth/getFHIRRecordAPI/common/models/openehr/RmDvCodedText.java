package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

public class RmDvCodedText {
    @Expose @SerializedName("_type") public final String _type = "DV_CODED_TEXT";
    @Expose public String value;
    @Expose @SerializedName("defining_code") public DefiningCode definingCode;

    public RmDvCodedText() {}

    public static class DefiningCode {
        @Expose @SerializedName("value_set") public String valueSet;
        @Expose public String symbol;

        public DefiningCode() {}
        public DefiningCode(String valueSet, String symbol) {
            this.valueSet = valueSet;
            this.symbol = symbol;
        }
    }
}
