package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

public class RmPartyIdentified {
    @Expose @SerializedName("_type") public final String _type = "PARTY_IDENTIFIED";
    @Expose public String name;
    @Expose public RmDvIdentifier externalRef;

    public RmPartyIdentified() {}
}
