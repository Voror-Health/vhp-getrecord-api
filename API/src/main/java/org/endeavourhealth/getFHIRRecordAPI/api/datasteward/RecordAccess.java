package org.endeavourhealth.getFHIRRecordAPI.api.datasteward;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * DataSteward's answer to {@code GET /userAccess/recordAccess?name=&application=}: what the original read from the
 * User Manager and Data Sharing Manager tables for one caller.
 *
 * @param name              the Casdoor user name asked about
 * @param userId            the user's Casdoor id (the User Manager key)
 * @param application       the User Manager application name asked about ({@code fhir-record-api})
 * @param applicationAccess whether the user's own application policy grants any access profile of that application
 *                          (was {@code UserCache.getExternalUserApplicationAccess}, checked by the original
 *                          ExternalAPIAccessFilter)
 * @param projects          the user's project assignments, one entry per project (was
 *                          {@code UserCache.getUserProjectForUserId} + {@code ProjectCache.getProjectDetails} +
 *                          {@code ProjectCache.getAllPublishersForValidProject(projectId, true)})
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RecordAccess(String name,
                           String userId,
                           String application,
                           boolean applicationAccess,
                           List<Project> projects) {

    public RecordAccess {
        projects = projects == null ? List.of() : List.copyOf(projects);
    }

    /**
     * @param configName the project's subscriber config name (the compassV2 database it reads)
     * @param active     the legacy DSM {@code isProjectActive} rule: active status, started, not ended, authorised
     * @param publishers ODS codes of the project's publishers; empty when the project is not active
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Project(String projectId,
                          String projectName,
                          String configName,
                          boolean active,
                          List<String> publishers) {

        public Project {
            publishers = publishers == null ? List.of() : List.copyOf(publishers);
        }
    }

    /** No access at all (DataSteward doesn't know the user). */
    public static RecordAccess none(String name, String application) {
        return new RecordAccess(name, null, application, false, List.of());
    }
}
