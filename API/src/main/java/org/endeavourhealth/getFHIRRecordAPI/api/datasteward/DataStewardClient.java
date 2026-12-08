package org.endeavourhealth.getFHIRRecordAPI.api.datasteward;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client for the vhp-datasteward machine API (same shape as vhp-recordviewer's). Replaces the GetRecord API's
 * direct reads of the old User Manager and Data Sharing Manager tables with one call,
 * {@code GET /userAccess/recordAccess?name=&application=} ({@link #getRecordAccess}), which answers both questions
 * the original asked of the library caches:
 * <ul>
 *     <li>may this user use the application at all ({@code UserCache.getExternalUserApplicationAccess}, asked by
 *     common/api's ExternalAPIAccessFilter), and</li>
 *     <li>which subscriber databases may they read, and which publishers' patients in them
 *     ({@code UserCache.getUserProjectForUserId}, {@code ProjectCache.getProjectDetails} and
 *     {@code ProjectCache.getAllPublishersForValidProject}, asked by {@code FhirUtil}).</li>
 * </ul>
 * <p>Calls are made with this app's Casdoor service token ({@code datasteward} config row; the service user needs
 * {@code vhp_service}). Answers are cached per user for {@link DataStewardConfig#cacheTtl()}, as the library caches
 * did; failures are never cached and are thrown.</p>
 */
public class DataStewardClient {

    private static final Logger LOG = LoggerFactory.getLogger(DataStewardClient.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private static volatile DataStewardClient instance;

    private final HttpClient httpClient;
    private final String baseUrl;
    private final ServiceTokenProvider tokenProvider;
    private final Duration cacheTtl;
    private final Duration timeout;
    private final Clock clock;
    private final Map<String, Cached> accessCache = new ConcurrentHashMap<>();

    private record Cached(RecordAccess access, Instant expires) {
    }

    public DataStewardClient(HttpClient httpClient, String baseUrl, ServiceTokenProvider tokenProvider,
                             Duration cacheTtl, Duration timeout, Clock clock) {
        this.httpClient = httpClient;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.tokenProvider = tokenProvider;
        this.cacheTtl = cacheTtl;
        this.timeout = timeout;
        this.clock = clock;
    }

    // ------------------------------------------------------------------------------------------
    // Singleton lifecycle (set up by the webapp's StartupConfig)
    // ------------------------------------------------------------------------------------------

    public static DataStewardClient create(DataStewardConfig config) {
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        ServiceTokenProvider tokens = new CasdoorServiceTokenProvider(
                http, config.casdoorEndpoint(), config.clientId(), config.clientSecret(),
                config.username(), config.password(), config.timeout(), Clock.systemUTC());
        return new DataStewardClient(http, config.url(), tokens, config.cacheTtl(), config.timeout(), Clock.systemUTC());
    }

    public static void initialise(DataStewardClient client) {
        instance = client;
    }

    public static void shutdown() {
        instance = null;
    }

    public static DataStewardClient getInstance() {
        DataStewardClient client = instance;
        if (client == null) {
            throw new IllegalStateException("DataStewardClient is not initialised - check the 'datasteward' config row"
                    + " for this app (see the start-up log)");
        }
        return client;
    }

    // ------------------------------------------------------------------------------------------

    /**
     * The user's access to {@code application} and their projects.
     *
     * @param userName the Casdoor user name (the request's principal)
     * @return {@link RecordAccess#none} when DataSteward doesn't know the user (HTTP 404)
     */
    public RecordAccess getRecordAccess(String userName, String application) throws Exception {
        if (userName == null || userName.isBlank()) {
            return RecordAccess.none(userName, application);
        }
        String key = userName + "|" + application;
        Cached cached = accessCache.get(key);
        if (cached != null && clock.instant().isBefore(cached.expires())) {
            return cached.access();
        }
        String body = get("/userAccess/recordAccess?name=" + encode(userName) + "&application=" + encode(application));
        RecordAccess access;
        if (body == null) {
            access = RecordAccess.none(userName, application);
        } else {
            try {
                access = JSON.readValue(body, RecordAccess.class);
            } catch (Exception ex) {
                throw new Exception("Unexpected DataSteward recordAccess response for " + userName + ": " + abbreviate(body), ex);
            }
        }
        accessCache.put(key, new Cached(access, clock.instant().plus(cacheTtl)));
        LOG.debug("DataSteward recordAccess {} / {}: access={}, projects={}", userName, application,
                access.applicationAccess(), access.projects().size());
        return access;
    }

    public void clearCache() {
        accessCache.clear();
    }

    // ------------------------------------------------------------------------------------------

    /** GETs a JSON resource. @return the body, or null on HTTP 404 */
    String get(String pathAndQuery) throws Exception {
        URI uri = URI.create(baseUrl + pathAndQuery);
        HttpResponse<String> response = send(uri, tokenProvider.getAccessToken());
        if (response.statusCode() == 401) {
            //token may have been revoked or the signing key rotated - get a fresh one and retry once
            tokenProvider.invalidate();
            response = send(uri, tokenProvider.getAccessToken());
        }
        if (response.statusCode() == 404) {
            return null;
        }
        if (response.statusCode() != 200) {
            throw new Exception("DataSteward call failed: HTTP " + response.statusCode() + " from " + uri + " - "
                    + abbreviate(response.body()));
        }
        return response.body();
    }

    private HttpResponse<String> send(URI uri, String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(timeout)
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/json")
                .GET()
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    public static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private static String abbreviate(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > 200 ? s.substring(0, 200) + "..." : s;
    }
}
