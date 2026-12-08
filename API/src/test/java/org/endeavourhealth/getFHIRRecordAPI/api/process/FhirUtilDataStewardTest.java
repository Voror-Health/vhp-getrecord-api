package org.endeavourhealth.getFHIRRecordAPI.api.process;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.endeavourhealth.getFHIRRecordAPI.api.datasteward.DataStewardClient;
import org.endeavourhealth.getFHIRRecordAPI.api.datasteward.RecordAccess;
import org.endeavourhealth.getFHIRRecordAPI.api.datasteward.ServiceTokenProvider;
import org.endeavourhealth.getFHIRRecordAPI.api.models.ConfigDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * FhirUtil.readDSMConfigsAndODSList with useDSM=true: the databases and publisher ODS codes a user may read now come
 * from DataSteward's recordAccess answer, mapped onto the same ConfigDetails as the UserCache / ProjectCache lookups
 * produced.
 */
class FhirUtilDataStewardTest {

    private final Map<String, RecordAccess> answers = new ConcurrentHashMap<>();
    private final List<String> asked = new ArrayList<>();

    @BeforeEach
    void setUp() {
        ServiceTokenProvider tokens = new ServiceTokenProvider() {
            public String getAccessToken() {
                return "t";
            }

            public void invalidate() {
            }
        };
        DataStewardClient.initialise(new DataStewardClient(HttpClient.newHttpClient(), "http://unused", tokens,
                Duration.ZERO, Duration.ofSeconds(1), Clock.systemUTC()) {
            @Override
            public RecordAccess getRecordAccess(String userName, String application) {
                asked.add(userName + "|" + application);
                return answers.getOrDefault(userName, RecordAccess.none(userName, application));
            }
        });
    }

    @AfterEach
    void tearDown() {
        DataStewardClient.shutdown();
    }

    private static FhirBundleParams dsmParams() throws Exception {
        FhirBundleParams fbp = new FhirBundleParams();
        fbp.setFhirConfigJsonNode(new ObjectMapper().readTree("""
                {"mode":"live","useDSM":true,
                 "config_mappings":[{"config":"subscriber_gp","db_type":"GP"},{"config":"subscriber_acute","db_type":"ACUTE"}]}
                """));
        fbp.setUseDSM(true);
        return fbp;
    }

    @Test
    void eachProjectBecomesItsDatabaseWithThePublishersOfActiveProjectsOnly() throws Exception {
        answers.put("alice", new RecordAccess("alice", "id", "fhir-record-api", true, List.of(
                new RecordAccess.Project("p1", "GP", "subscriber_gp", true, List.of("F84001", "F84002")),
                new RecordAccess.Project("p2", "Acute", "subscriber_acute", false, List.of("R1H")),
                new RecordAccess.Project("p3", "No database", null, true, List.of("X1")))));

        FhirBundleParams fbp = FhirUtil.readDSMConfigsAndODSList(dsmParams(), "alice");

        assertEquals(List.of("alice|fhir-record-api"), asked);
        List<ConfigDetails> configs = fbp.getDsmConfigDetails();
        assertEquals(2, configs.size(), "a project without a config name is skipped, as before");
        assertEquals("subscriber_gp", configs.get(0).getConfigName());
        assertEquals("GP", configs.get(0).getDbtype());
        assertEquals(List.of("F84001", "F84002"), configs.get(0).getValidOrgs());
        assertEquals("subscriber_acute", configs.get(1).getConfigName());
        assertEquals("ACUTE", configs.get(1).getDbtype());
        assertEquals(List.of(), configs.get(1).getValidOrgs(), "an inactive project's patients are all filtered out");
    }

    @Test
    void aUserWithNoProjectsGetsNoDatabases() throws Exception {
        FhirBundleParams fbp = FhirUtil.readDSMConfigsAndODSList(dsmParams(), "nobody");
        assertTrue(fbp.getDsmConfigDetails().isEmpty());
    }

    @Test
    void noUserGetsNoDatabasesAndNoLookup() throws Exception {
        FhirBundleParams fbp = FhirUtil.readDSMConfigsAndODSList(dsmParams(), null);
        assertTrue(fbp.getDsmConfigDetails().isEmpty());
        assertTrue(asked.isEmpty());
    }

    @Test
    void anUnmappedConfigNameLeavesNoDatabasesAsBefore() throws Exception {
        answers.put("bob", new RecordAccess("bob", "id", "fhir-record-api", true, List.of(
                new RecordAccess.Project("p9", "Unmapped", "subscriber_unknown", true, List.of("A1")))));
        // getMappedDBType throws ResourceNotFoundException, which readDSMConfigsAndODSList logs (original behaviour)
        FhirBundleParams fbp = FhirUtil.readDSMConfigsAndODSList(dsmParams(), "bob");
        assertNull(fbp.getDsmConfigDetails());
    }
}
