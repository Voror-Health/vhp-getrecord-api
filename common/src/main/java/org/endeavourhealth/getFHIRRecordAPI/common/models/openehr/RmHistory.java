package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import java.util.List;

public class RmHistory {
    @Expose @SerializedName("_type") public final String _type = "HISTORY";
    @Expose public RmDvDateTime origin;
    @Expose public List<RmPointEvent> events;

    public RmHistory() {}
}
