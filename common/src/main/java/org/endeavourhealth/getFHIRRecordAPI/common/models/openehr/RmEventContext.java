package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import java.util.List;

public class RmEventContext {
    @Expose @SerializedName("_type") public final String _type = "EVENT_CONTEXT";
    @Expose @SerializedName("start_time") public RmDvDateTime startTime;
    @Expose @SerializedName("end_time") public RmDvDateTime endTime;
    @Expose public RmDvCodedText setting;
    @Expose @SerializedName("other_context") public List<RmCluster> otherContext;

    public RmEventContext() {}
}
