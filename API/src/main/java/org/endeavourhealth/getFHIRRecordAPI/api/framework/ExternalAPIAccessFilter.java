package org.endeavourhealth.getFHIRRecordAPI.api.framework;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.endeavourhealth.getFHIRRecordAPI.api.datasteward.DataStewardClient;
import org.endeavourhealth.getFHIRRecordAPI.api.datasteward.RecordAccess;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.security.Principal;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Jakarta / Casdoor port of common/api's {@code org.endeavourhealth.coreui.framework.ExternalAPIAccessFilter}.
 *
 * <p>The original took the raw {@code Authorization} header, asked Keycloak's userinfo endpoint who it belonged to
 * (config row {@code keycloak_filter}/{@code ex_access_filter}), checked
 * {@code UserCache.getExternalUserApplicationAccess(sub, app_name)} against the User Manager tables, and then put the
 * Keycloak {@code sub} into a {@code user_id} request header for the endpoints. Now:</p>
 * <ul>
 *     <li>the Casdoor valve has already validated the token and set the principal (no principal: 401);</li>
 *     <li>the application access check is DataSteward's
 *     {@code /userAccess/recordAccess} answer ({@link RecordAccess#applicationAccess()}): the user's own
 *     application policy must grant an access profile of {@code app_name} ({@code fhir-record-api}), as before.
 *     No access: 403, as before. DataSteward unreachable: 503 (the original answered 403 to any error);</li>
 *     <li>the endpoints still read the caller from the {@code user_id} header, which is now the Casdoor user
 *     <b>name</b>. As before, a {@code user_id} header sent by the caller is replaced, never trusted.</li>
 * </ul>
 * <p>Requests whose URL contains {@code healthCheck} pass straight through, as in the original.</p>
 */
public class ExternalAPIAccessFilter implements Filter {
    private static final Logger LOG = LoggerFactory.getLogger(ExternalAPIAccessFilter.class);

    /** The User Manager application name when web.xml doesn't set {@code app_name} (the original's value). */
    public static final String DEFAULT_APP_NAME = "fhir-record-api";
    public static final String USER_ID_HEADER = "user_id";

    private static volatile String appName = DEFAULT_APP_NAME;

    /** The User Manager application name this webapp checks access to (FhirUtil asks for the same one). */
    public static String getAppName() {
        return appName;
    }

    @Override
    public void init(FilterConfig filterConfig) {
        String param = filterConfig.getInitParameter("app_name");
        if (param != null && !param.isBlank()) {
            appName = param.trim();
        }
        LOG.info("ExternalAPIAccessFilter checks User Manager access to application '{}'", appName);
    }

    @Override
    public void doFilter(ServletRequest servletRequest, ServletResponse servletResponse, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) servletRequest;
        HttpServletResponse response = (HttpServletResponse) servletResponse;

        // no access check for healthCheck requests (as the original)
        if (request.getRequestURL().toString().contains("healthCheck")) {
            chain.doFilter(request, response);
            return;
        }

        Principal principal = request.getUserPrincipal();
        if (principal == null || principal.getName() == null || principal.getName().isBlank()) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Missing or invalid Authorization header");
            return;
        }
        String userName = principal.getName();

        RecordAccess access;
        try {
            access = DataStewardClient.getInstance().getRecordAccess(userName, appName);
        } catch (Exception ex) {
            LOG.error("Could not check {}'s access to {} with DataSteward", userName, appName, ex);
            response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE, "Access check unavailable");
            return;
        }

        if (!access.applicationAccess()) {
            LOG.info("User {} has no User Manager access to {}", userName, appName);
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Access is Forbidden");
            return;
        }

        chain.doFilter(new UserIdRequest(request, userName), response);
    }

    @Override
    public void destroy() {
    }

    /** The request with {@code user_id} set to the authenticated user (any caller-sent value is hidden). */
    static final class UserIdRequest extends HttpServletRequestWrapper {
        private final String userId;

        UserIdRequest(HttpServletRequest request, String userId) {
            super(request);
            this.userId = userId;
        }

        private static boolean isUserIdHeader(String name) {
            return USER_ID_HEADER.equalsIgnoreCase(name);
        }

        @Override
        public String getHeader(String name) {
            return isUserIdHeader(name) ? userId : super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            return isUserIdHeader(name) ? Collections.enumeration(Set.of(userId)) : super.getHeaders(name);
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            Set<String> names = new LinkedHashSet<>();
            Enumeration<String> e = super.getHeaderNames();
            while (e != null && e.hasMoreElements()) {
                String n = e.nextElement();
                if (!isUserIdHeader(n)) {
                    names.add(n);
                }
            }
            names.add(USER_ID_HEADER);
            return Collections.enumeration(names);
        }
    }
}
