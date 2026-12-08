package org.endeavourhealth.getFHIRRecordAPI.api.framework;

import com.codahale.metrics.MetricRegistry;
import io.dropwizard.metrics.jersey31.InstrumentedResourceMethodApplicationListener;
import org.endeavourhealth.common.utility.MetricsHelper;
import org.glassfish.jersey.jackson.JacksonFeature;
import org.glassfish.jersey.server.ResourceConfig;
import org.glassfish.jersey.server.filter.RolesAllowedDynamicFeature;

/**
 * Replaces the original web.xml's Jersey init-params: the endpoint package, {@link JacksonFeature} and (for the
 * Keycloak {@code CustomRolesAllowedFeature}) {@link RolesAllowedDynamicFeature}. The endpoints have no
 * {@code @RolesAllowed}; the role check is {@link PathRoleFilter} in web.xml.
 *
 * <p>Not carried over: common/api's {@code org.endeavourhealth.coreui.endpoints} package (audit, cache, config,
 * security and user manager endpoints of the DDS UIs, never part of this API's contract) and the swagger 1.5
 * {@code io.swagger.jaxrs.listing} resources (no endpoint carried swagger annotations).</p>
 */
public class JerseyApplication extends ResourceConfig {

    public JerseyApplication() {
        packages("org.endeavourhealth.getFHIRRecordAPI.api.endpoints");

        register(JacksonFeature.class);
        register(RolesAllowedDynamicFeature.class);

        //simply register the MetricsRegistry (which is already configured to connect to Graphite) with the app
        MetricRegistry registry = MetricsHelper.getRegistry();
        register(new InstrumentedResourceMethodApplicationListener(registry));
    }
}
