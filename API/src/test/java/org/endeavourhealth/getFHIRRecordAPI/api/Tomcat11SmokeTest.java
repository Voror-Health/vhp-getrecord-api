package org.endeavourhealth.getFHIRRecordAPI.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat;
import org.endeavourhealth.getFHIRRecordAPI.api.datasteward.DataStewardClient;
import org.endeavourhealth.getFHIRRecordAPI.api.datasteward.ServiceTokenProvider;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Deploys the webapp (real web.xml and META-INF/context.xml) on an embedded Tomcat 11 and calls it over HTTP.
 *
 * <p>The Casdoor valve named in context.xml is replaced on the test classpath by a stand-in that takes the user and
 * roles from X-Test-* headers and applies the webapp's {@code protected_paths} / {@code required_roles}. DataSteward
 * is a local HTTP stub. There is no config DB (surefire points CONFIG_JDBC_URL at a closed port), so the patient
 * endpoints are exercised up to the point where they read the run_mode config and open a compassV2 database.</p>
 */
@Timeout(180)
class Tomcat11SmokeTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String ROLE = "vhp_getrecord_api";
    /** passes the NHS number check digit */
    private static final String VALID_NHS = "9434765919";

    private static Tomcat tomcat;
    private static HttpServer dataSteward;
    private static String base;
    private static final List<String> dataStewardCalls = new CopyOnWriteArrayList<>();
    private static final HttpClient http = HttpClient.newHttpClient();

    private static String access(String name, boolean applicationAccess) {
        return """
                {"name":"%s","userId":"casdoor-id-%s","application":"fhir-record-api","applicationAccess":%s,
                 "projects":[{"projectId":"p1","projectName":"GP","configName":"subscriber_gp","active":true,"publishers":["F84001"]}]}
                """.formatted(name, name, applicationAccess);
    }

    @BeforeAll
    static void start(@TempDir Path tempDir) throws Exception {
        dataSteward = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        dataSteward.createContext("/ds/", exchange -> {
            URI uri = exchange.getRequestURI();
            dataStewardCalls.add(exchange.getRequestMethod() + " " + uri.getPath() + "?" + uri.getRawQuery()
                    + " auth=" + exchange.getRequestHeaders().getFirst("Authorization"));
            String query = uri.getRawQuery() == null ? "" : uri.getRawQuery();
            int status = 200;
            String body;
            if (!uri.getPath().equals("/ds/userAccess/recordAccess") || !query.contains("application=fhir-record-api")) {
                status = 404;
                body = "";
            } else if (query.contains("name=alice&")) {
                body = access("alice", true);
            } else if (query.contains("name=bob&")) {
                body = access("bob", false);
            } else if (query.contains("name=dsdown&")) {
                status = 500;
                body = "database down";
            } else {
                status = 404;
                body = "No such Casdoor user";
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            }
            exchange.close();
        });
        dataSteward.start();

        tomcat = new Tomcat();
        tomcat.setBaseDir(tempDir.resolve("tomcat").toString());
        tomcat.setPort(0);
        tomcat.getConnector();
        Context ctx = tomcat.addWebapp("/getrecord", Path.of("src/main/webapp").toAbsolutePath().toString());
        ctx.setParentClassLoader(Tomcat11SmokeTest.class.getClassLoader());
        tomcat.start();
        assertEquals("STARTED", ctx.getStateName(), "webapp failed to start - see log");

        base = "http://127.0.0.1:" + tomcat.getConnector().getLocalPort() + "/getrecord";

        // no config DB in tests, so StartupConfig could not configure DataSteward; point it at the stub
        ServiceTokenProvider tokens = new ServiceTokenProvider() {
            public String getAccessToken() {
                return "service-token";
            }

            public void invalidate() {
            }
        };
        String dsUrl = "http://127.0.0.1:" + dataSteward.getAddress().getPort() + "/ds";
        DataStewardClient.initialise(new DataStewardClient(HttpClient.newHttpClient(), dsUrl, tokens,
                Duration.ZERO, Duration.ofSeconds(5), Clock.systemUTC()));
    }

    @AfterAll
    static void stop() throws Exception {
        DataStewardClient.shutdown();
        if (tomcat != null) {
            tomcat.stop();
            tomcat.destroy();
        }
        if (dataSteward != null) {
            dataSteward.stop(0);
        }
    }

    @BeforeEach
    void clearCalls() {
        dataStewardCalls.clear();
    }

    private static HttpResponse<String> get(String path, String user, String roles) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path)).GET();
        return send(b, user, roles);
    }

    private static HttpResponse<String> post(String path, String json, String user, String roles) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        return send(b, user, roles);
    }

    private static HttpResponse<String> send(HttpRequest.Builder b, String user, String roles) throws Exception {
        if (user != null) {
            b.header("X-Test-User", user);
        }
        if (roles != null) {
            b.header("X-Test-Roles", roles);
        }
        return http.send(b.timeout(Duration.ofSeconds(60)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String structuredRecordRequest(String nhsNumber) {
        return """
                {"resourceType":"Parameters","parameter":[
                  {"name":"patientNHSNumber","valueIdentifier":{"system":"https://fhir.hl7.org.uk/Id/nhs-number","value":"%s"}}]}
                """.formatted(nhsNumber);
    }

    // ------------------------------------------------------------------ authentication and roles

    @Test
    void everyPathNeedsAToken() throws Exception {
        assertEquals(401, post("/patient/$getstructuredrecord", structuredRecordRequest(VALID_NHS), null, null).statusCode());
        assertEquals(401, get("/openehr/compositions/" + VALID_NHS, null, null).statusCode());
        assertEquals(401, get("/api/v2/ontologies/nhs/object-types", null, null).statusCode());
        assertEquals(401, get("/api/v2/ontologies/nhs/objects/patient/" + VALID_NHS, null, null).statusCode());
        assertTrue(dataStewardCalls.isEmpty());
    }

    @Test
    void everyPathNeedsTheGetRecordRole() throws Exception {
        // /patient and /openehr: PathRoleFilter; /api: the valve's required_roles
        assertEquals(403, post("/patient/$getstructuredrecord", structuredRecordRequest(VALID_NHS), "alice", "vhp_ui_user").statusCode());
        assertEquals(403, get("/openehr/compositions/" + VALID_NHS, "alice", "vhp_service").statusCode());
        assertEquals(403, get("/api/v2/ontologies/nhs/object-types", "alice", "vhp_ui_admin").statusCode());
        assertTrue(dataStewardCalls.isEmpty(), "role checks come before the DataSteward lookup");
    }

    @Test
    void theUserNeedsUserManagerAccessToTheApplication() throws Exception {
        assertEquals(403, get("/api/v2/ontologies/nhs/object-types", "bob", ROLE).statusCode(), "policy grants no fhir-record-api profile");
        assertEquals(403, get("/api/v2/ontologies/nhs/object-types", "stranger", ROLE).statusCode(), "unknown to DataSteward");
        assertEquals(503, get("/api/v2/ontologies/nhs/object-types", "dsdown", ROLE).statusCode(), "DataSteward failing");
        assertEquals(3, dataStewardCalls.size());
        assertTrue(dataStewardCalls.get(0).contains("/ds/userAccess/recordAccess?name=bob&application=fhir-record-api auth=Bearer service-token"),
                dataStewardCalls.toString());
    }

    // ------------------------------------------------------------------ endpoints reached

    @Test
    void palantirObjectTypesAreServedToAnAllowedUser() throws Exception {
        HttpResponse<String> r = get("/api/v2/ontologies/nhs/object-types", "alice", ROLE);
        assertEquals(200, r.statusCode(), r.body());
        JsonNode body = MAPPER.readTree(r.body());
        assertTrue(body.get("data").isArray() && body.get("data").size() == 2, r.body());
        // (it sends HSTS on HTTPS requests only)
        assertEquals("nosniff", r.headers().firstValue("X-Content-Type-Options").orElse(null),
                "HttpHeaderSecurityFilter still applies");

        HttpResponse<String> one = get("/api/v2/ontologies/nhs/object-types/patient", "alice", ROLE);
        assertEquals(200, one.statusCode(), one.body());

        // known bug of the original, kept: the 404 message shows the Java expression, not the object type
        HttpResponse<String> unknown = get("/api/v2/ontologies/nhs/object-types/Patient", "alice", ROLE);
        assertEquals(404, unknown.statusCode());
        assertEquals("{\"error\":\"Object type '\" + objectType + \"' not found\"}", unknown.body());
    }

    @Test
    void anInvalidNhsNumberIsA400OperationOutcome() throws Exception {
        HttpResponse<String> r = post("/patient/$getstructuredrecord", structuredRecordRequest("1234567890"), "alice", ROLE);
        assertEquals(400, r.statusCode(), r.body());
        JsonNode body = MAPPER.readTree(r.body());
        assertEquals("OperationOutcome", body.get("resourceType").asText());
        assertTrue(body.toString().contains("NHS number validation failed"), r.body());

        assertEquals(400, get("/openehr/compositions/123", "alice", ROLE).statusCode());
        assertEquals(400, get("/api/v2/ontologies/nhs/objects/patient/ABC", "alice", ROLE).statusCode());
    }

    @Test
    void aValidRequestReachesTheRecordLookup() throws Exception {
        // no config DB in tests: run_mode can't be read, so no database is searched and the patient is "not found"
        HttpResponse<String> fhir = post("/patient/$getstructuredrecord", structuredRecordRequest(VALID_NHS), "alice", ROLE);
        assertEquals(404, fhir.statusCode(), fhir.body());

        HttpResponse<String> palantir = get("/api/v2/ontologies/nhs/objects/patient/" + VALID_NHS, "alice", ROLE);
        assertEquals(404, palantir.statusCode(), palantir.body());
        assertTrue(palantir.body().contains("error"), palantir.body());

        HttpResponse<String> openEhr = get("/openehr/compositions/" + VALID_NHS, "alice", ROLE);
        assertTrue(openEhr.statusCode() == 404 || openEhr.statusCode() == 500, openEhr.statusCode() + " " + openEhr.body());
    }

    // ------------------------------------------------------------------ FHIR content negotiation (VHP, 2026-12-08)

    private static HttpResponse<String> postFhir(String query, String body, String contentType, String accept)
            throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + "/patient/$getstructuredrecord" + query))
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (contentType != null) {
            b.header("Content-Type", contentType);
        }
        if (accept != null) {
            b.header("Accept", accept);
        }
        return send(b, "alice", ROLE);
    }

    private static final String XML_REQUEST = """
            <Parameters xmlns="http://hl7.org/fhir"><parameter><name value="patientNHSNumber"/>
            <valueIdentifier><system value="https://fhir.hl7.org.uk/Id/nhs-number"/><value value="%s"/></valueIdentifier>
            </parameter></Parameters>
            """;

    @Test
    void fhirJsonAndXmlRequestsAreAccepted() throws Exception {
        // the original answered 415 to application/fhir+json; now both reach the record lookup (404 without a config DB)
        HttpResponse<String> fhirJson = postFhir("", structuredRecordRequest(VALID_NHS), "application/fhir+json", null);
        assertEquals(404, fhirJson.statusCode(), fhirJson.body());
        HttpResponse<String> xml = postFhir("", XML_REQUEST.formatted(VALID_NHS), "application/fhir+xml", null);
        assertEquals(404, xml.statusCode(), xml.body());
        // the XML request was read: its NHS number is checked
        assertEquals(400, postFhir("", XML_REQUEST.formatted("1234567890"), "application/fhir+xml", null).statusCode());
    }

    @Test
    void errorsAreOperationOutcomesInTheNegotiatedFormat() throws Exception {
        HttpResponse<String> notFound = postFhir("", structuredRecordRequest(VALID_NHS), "application/json", null);
        assertEquals(404, notFound.statusCode());
        assertTrue(notFound.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
        assertEquals("OperationOutcome", MAPPER.readTree(notFound.body()).get("resourceType").asText(), notFound.body());
        assertEquals("not-found", MAPPER.readTree(notFound.body()).at("/issue/0/code").asText());

        HttpResponse<String> fhirJson = postFhir("", structuredRecordRequest("1234567890"), "application/json", "application/fhir+json");
        assertEquals(400, fhirJson.statusCode());
        assertTrue(fhirJson.headers().firstValue("Content-Type").orElse("").startsWith("application/fhir+json"));
        assertEquals("invalid", MAPPER.readTree(fhirJson.body()).at("/issue/0/code").asText());

        HttpResponse<String> xml = postFhir("?_format=xml", structuredRecordRequest("1234567890"), "application/json", "application/json");
        assertEquals(400, xml.statusCode());
        assertTrue(xml.headers().firstValue("Content-Type").orElse("").startsWith("application/fhir+xml"));
        assertTrue(xml.body().contains("<OperationOutcome xmlns=\"http://hl7.org/fhir\">"), xml.body());
        assertTrue(xml.body().contains("NHS number validation failed"), xml.body());
    }

    @Test
    void unsupportedFormatsAndBadBodies() throws Exception {
        assertEquals(406, postFhir("", structuredRecordRequest(VALID_NHS), "application/json", "text/html").statusCode());
        HttpResponse<String> r5 = postFhir("", structuredRecordRequest(VALID_NHS), "application/json",
                "application/fhir+json; fhirVersion=5.0");
        assertEquals(406, r5.statusCode(), "only STU3 and R4 are served");
        assertTrue(r5.body().contains("fhirVersion=4.0"), r5.body());

        HttpResponse<String> plain = postFhir("", structuredRecordRequest(VALID_NHS), "text/plain", null);
        assertEquals(415, plain.statusCode());
        assertEquals("not-supported", MAPPER.readTree(plain.body()).at("/issue/0/code").asText());

        HttpResponse<String> broken = postFhir("", "{not json", "application/json", null);
        assertEquals(400, broken.statusCode(), broken.body());
        assertEquals("structure", MAPPER.readTree(broken.body()).at("/issue/0/code").asText());
        assertEquals(400, postFhir("", "", "application/json", null).statusCode(), "empty body");
        assertTrue(dataStewardCalls.stream().allMatch(c -> c.contains("name=alice&")));
    }

    @Test
    void r4IsServedOnRequestAndOnTheR4Path() throws Exception {
        // no config DB: the lookup ends in a 404 OperationOutcome, which shows the version that was negotiated
        HttpResponse<String> byMime = postFhir("", structuredRecordRequest(VALID_NHS), "application/fhir+json",
                "application/fhir+json; fhirVersion=4.0");
        assertEquals(404, byMime.statusCode(), byMime.body());
        assertTrue(byMime.headers().firstValue("Content-Type").orElse("").toLowerCase().contains("fhirversion=4.0"),
                byMime.headers().map().toString());
        assertEquals("not-found", MAPPER.readTree(byMime.body()).at("/issue/0/code").asText());

        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + "/R4/patient/$getstructuredrecord"))
                .header("Content-Type", "application/fhir+json")
                .POST(HttpRequest.BodyPublishers.ofString(structuredRecordRequest(VALID_NHS)));
        HttpResponse<String> byPath = send(b, "alice", ROLE);
        assertEquals(404, byPath.statusCode(), byPath.body());
        assertTrue(byPath.headers().firstValue("Content-Type").orElse("").toLowerCase().contains("fhirversion=4.0"));

        HttpRequest.Builder conflict = HttpRequest.newBuilder(URI.create(base + "/R4/patient/$getstructuredrecord"))
                .header("Content-Type", "application/fhir+json")
                .header("Accept", "application/fhir+json; fhirVersion=3.0")
                .POST(HttpRequest.BodyPublishers.ofString(structuredRecordRequest(VALID_NHS)));
        HttpResponse<String> c = send(conflict, "alice", ROLE);
        assertEquals(406, c.statusCode(), c.body());
        assertTrue(c.body().contains("R4 only"), c.body());

        HttpRequest.Builder xml = HttpRequest.newBuilder(URI.create(base + "/R4/patient/$getstructuredrecord?_format=xml"))
                .header("Content-Type", "application/fhir+xml")
                .POST(HttpRequest.BodyPublishers.ofString(XML_REQUEST.formatted("1234567890")));
        HttpResponse<String> x = send(xml, "alice", ROLE);
        assertEquals(400, x.statusCode(), "an R4 XML request is read: its NHS number is checked");
        assertTrue(x.body().contains("<OperationOutcome xmlns=\"http://hl7.org/fhir\">"), x.body());

        // the R4 path is protected like the others
        HttpRequest.Builder anon = HttpRequest.newBuilder(URI.create(base + "/R4/patient/$getstructuredrecord"))
                .POST(HttpRequest.BodyPublishers.ofString(structuredRecordRequest(VALID_NHS)));
        assertEquals(401, send(anon, null, null).statusCode());
        assertEquals(403, send(HttpRequest.newBuilder(URI.create(base + "/R4/patient/$getstructuredrecord"))
                .POST(HttpRequest.BodyPublishers.ofString(structuredRecordRequest(VALID_NHS))), "alice", "vhp_ui_user").statusCode());
    }

    @Test
    void anInternalErrorIsGenericWithAReference() throws Exception {
        // a demographicsOnly parameter without its part makes FhirUtil throw a NullPointerException (original bug)
        String body = """
                {"resourceType":"Parameters","parameter":[
                  {"name":"patientNHSNumber","valueIdentifier":{"system":"https://fhir.hl7.org.uk/Id/nhs-number","value":"%s"}},
                  {"name":"demographicsOnly"}]}
                """.formatted(VALID_NHS);
        HttpResponse<String> r = postFhir("", body, "application/fhir+json", "application/fhir+json");
        assertEquals(500, r.statusCode(), r.body());
        JsonNode issue = MAPPER.readTree(r.body()).at("/issue/0");
        assertEquals("exception", issue.get("code").asText());
        String diagnostics = issue.get("diagnostics").asText();
        assertTrue(diagnostics.matches("An internal error occurred while building the record\\. Reference: [0-9a-f-]{36}"),
                diagnostics);
        assertFalse(r.body().contains("NullPointerException") || r.body().contains("Cannot invoke"),
                "no exception detail reaches the caller: " + r.body());
    }

    @Test
    void unknownPathsAre404() throws Exception {
        assertEquals(404, get("/public/wellknown/authconfig", "alice", ROLE).statusCode(), "the Keycloak config servlet is gone");
    }
}
