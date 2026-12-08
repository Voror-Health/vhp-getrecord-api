package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

public class RmIsmTransition {
    @Expose @SerializedName("_type") public final String _type = "ISM_TRANSITION";
    @Expose @SerializedName("current_state") public RmDvCodedText currentState;
    @Expose @SerializedName("action_uid") public RmDvIdentifier actionUid;
    @Expose public RmDvDateTime time;
    @Expose public String reason;

    public RmIsmTransition() {}
}
