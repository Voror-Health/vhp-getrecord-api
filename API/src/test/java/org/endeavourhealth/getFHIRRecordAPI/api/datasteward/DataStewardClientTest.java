package org.endeavourhealth.getFHIRRecordAPI.api.datasteward;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** The DataSteward call that replaced UserCache / ProjectCache, against a local stub. */
class DataStewardClientTest {

    static final String ALICE = """
            {"name":"al ice&x","userId":"casdoor-id","application":"fhir-record-api","applicationAccess":true,"extra":1,
             "projects":[{"projectId":"p1","projectName":"GP","configName":"subscriber_gp","active":true,"publishers":["F84001","F84002"]},
                         {"projectId":"p2","projectName":"Acute","configName":"subscriber_acute","active":false,"publishers":[]}]}
            """;

    private HttpServer server;
    private final List<String> calls = new CopyOnWriteArrayList<>();
    private final AtomicInteger unauthorisedLeft = new AtomicInteger();
    private final AtomicInteger tokensIssued = new AtomicInteger();
    private MutableClock clock;
    private DataStewardClient client;

    static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-07T10:00:00Z");

        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        public Instant instant() {
            return now;
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ds/", ex -> {
            String q = ex.getRequestURI().getRawQuery();
            calls.add(ex.getRequestURI().getPath() + "?" + q + " " + ex.getRequestHeaders().getFirst("Authorization"));
            int status;
            String body;
            if (unauthorisedLeft.getAndDecrement() > 0) {
                status = 401;
                body = "expired";
            } else if (!ex.getRequestURI().getPath().equals("/ds/userAccess/recordAccess")) {
                status = 404;
                body = "";
            } else if (q.equals("name=al+ice%26x&application=fhir-record-api")) {
                status = 200;
                body = ALICE;
            } else if (q.startsWith("name=broken")) {
                status = 500;
                body = "boom";
            } else {
                status = 404;
                body = "No such Casdoor user";
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                try (OutputStream out = ex.getResponseBody()) {
                    out.write(bytes);
                }
            }
            ex.close();
        });
        server.start();
        clock = new MutableClock();
        ServiceTokenProvider tokens = new ServiceTokenProvider() {
            public String getAccessToken() {
                return "tok" + tokensIssued.get();
            }

            public void invalidate() {
                tokensIssued.incrementAndGet();
            }
        };
        client = new DataStewardClient(HttpClient.newHttpClient(),
                "http://127.0.0.1:" + server.getAddress().getPort() + "/ds/", tokens,
                Duration.ofMinutes(5), Duration.ofSeconds(5), clock);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void readsTheUsersAccessAndProjectsWithTheServiceToken() throws Exception {
        RecordAccess access = client.getRecordAccess("al ice&x", "fhir-record-api");
        assertTrue(access.applicationAccess());
        assertEquals("casdoor-id", access.userId());
        assertEquals(2, access.projects().size());
        RecordAccess.Project gp = access.projects().get(0);
        assertEquals("subscriber_gp", gp.configName());
        assertTrue(gp.active());
        assertEquals(List.of("F84001", "F84002"), gp.publishers());
        assertFalse(access.projects().get(1).active());
        assertEquals(List.of("/ds/userAccess/recordAccess?name=al+ice%26x&application=fhir-record-api Bearer tok0"), calls,
                "query values are encoded and the service token is sent");
    }

    @Test
    void cachesPerUserUntilTheTtlExpires() throws Exception {
        client.getRecordAccess("al ice&x", "fhir-record-api");
        client.getRecordAccess("al ice&x", "fhir-record-api");
        assertEquals(1, calls.size());
        clock.now = clock.now.plus(Duration.ofMinutes(6));
        client.getRecordAccess("al ice&x", "fhir-record-api");
        assertEquals(2, calls.size());
    }

    @Test
    void anUnknownUserHasNoAccess() throws Exception {
        RecordAccess access = client.getRecordAccess("nobody", "fhir-record-api");
        assertFalse(access.applicationAccess());
        assertTrue(access.projects().isEmpty());
        assertFalse(client.getRecordAccess("", "fhir-record-api").applicationAccess());
        assertEquals(1, calls.size(), "a blank name is not sent");
    }

    @Test
    void failuresAreThrownAndNotCached() {
        assertThrows(Exception.class, () -> client.getRecordAccess("broken", "fhir-record-api"));
        assertThrows(Exception.class, () -> client.getRecordAccess("broken", "fhir-record-api"));
        assertEquals(2, calls.size());
    }

    @Test
    void a401GetsAFreshTokenAndRetriesOnce() throws Exception {
        unauthorisedLeft.set(1);
        assertTrue(client.getRecordAccess("al ice&x", "fhir-record-api").applicationAccess());
        assertEquals(2, calls.size());
        assertTrue(calls.get(1).endsWith("Bearer tok1"), calls.toString());

        unauthorisedLeft.set(2);
        client.clearCache();
        Exception ex = assertThrows(Exception.class, () -> client.getRecordAccess("al ice&x", "fhir-record-api"));
        assertTrue(ex.getMessage().contains("HTTP 401"), ex.getMessage());
    }
}
