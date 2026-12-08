package org.endeavourhealth.getFHIRRecordAPI.common.models.openehr;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

public class RmArchetypeDetails {
    @Expose @SerializedName("_type") public final String _type = "ARCHETYPE_DETAILS";
    @Expose @SerializedName("archetype_id") public ArchetypeId archetypeId;
    @Expose @SerializedName("rm_version") public String rmVersion = "1.1.0";

    public RmArchetypeDetails() {}

    public static class ArchetypeId {
        @Expose public String value;

        public ArchetypeId() {}
        public ArchetypeId(String value) { this.value = value; }
    }
}
