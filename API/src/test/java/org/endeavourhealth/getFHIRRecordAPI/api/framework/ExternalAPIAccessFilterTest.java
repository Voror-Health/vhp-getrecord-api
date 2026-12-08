package org.endeavourhealth.getFHIRRecordAPI.api.framework;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The user_id header the endpoints read is always the authenticated user, never a value the caller sent. */
class ExternalAPIAccessFilterTest {

    private static HttpServletRequest requestWithHeaders(Map<String, String> headers) {
        return (HttpServletRequest) Proxy.newProxyInstance(HttpServletRequest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getHeader" -> headers.get((String) args[0]);
                    case "getHeaders" -> headers.containsKey((String) args[0])
                            ? Collections.enumeration(List.of(headers.get((String) args[0])))
                            : Collections.emptyEnumeration();
                    case "getHeaderNames" -> Collections.enumeration(headers.keySet());
                    default -> null;
                });
    }

    @Test
    void aCallerSentUserIdIsReplacedByThePrincipal() {
        HttpServletRequest original = requestWithHeaders(Map.of("User_Id", "someone-else", "Accept", "application/json"));
        HttpServletRequest wrapped = new ExternalAPIAccessFilter.UserIdRequest(original, "alice");

        assertEquals("alice", wrapped.getHeader("user_id"));
        assertEquals("alice", wrapped.getHeader("USER_ID"));
        assertEquals(List.of("alice"), Collections.list(wrapped.getHeaders("user_id")));
        List<String> names = Collections.list(wrapped.getHeaderNames());
        assertEquals(1, names.stream().filter(n -> n.equalsIgnoreCase("user_id")).count(), names.toString());
        assertTrue(names.contains("Accept"));
        assertEquals("application/json", wrapped.getHeader("Accept"));
    }

    @Test
    void theApplicationNameDefaultsToTheOriginals() {
        assertEquals("fhir-record-api", ExternalAPIAccessFilter.DEFAULT_APP_NAME);
    }
}
