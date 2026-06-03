package com.assessment.core.services.impl;

import com.assessment.core.services.WeatherService;
import com.assessment.core.services.WeatherServiceResolver;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.osgi.service.component.annotations.ReferencePolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Aggregates all registered {@link WeatherService} factory instances and resolves
 * the correct one by tenant ID.
 *
 * OSGi DS bind/unbind pattern:
 *   @Reference is placed on the bind METHOD, not on the field.
 *   Placing @Reference on a final field is invalid — the Service Component
 *   Runtime cannot inject into final fields, which causes component registration
 *   to fail and puts the bundle into an ERROR state (packages no longer exported,
 *   which breaks HTL class resolution at compile time).
 *
 *   The field itself remains final and is populated exclusively through
 *   bindWeatherService / unbindWeatherService, which the SCR invokes on each
 *   service arrival/departure. CopyOnWriteArrayList makes those operations safe
 *   under concurrent request handling without explicit synchronisation.
 */
@Component(service = WeatherServiceResolver.class, immediate = true)
public class WeatherServiceResolverImpl implements WeatherServiceResolver {

    private static final Logger LOG = LoggerFactory.getLogger(WeatherServiceResolverImpl.class);
    private static final String DEFAULT_TENANT = "default";

    private final List<WeatherService> services = new CopyOnWriteArrayList<>();

    @Reference(
            service = WeatherService.class,
            cardinality = ReferenceCardinality.MULTIPLE,
            policy = ReferencePolicy.DYNAMIC,
            unbind = "unbindWeatherService")
    protected void bindWeatherService(WeatherService service) {
        services.add(service);
        LOG.debug("Bound WeatherService for tenant '{}'", service.getTenantId());
    }

    protected void unbindWeatherService(WeatherService service) {
        services.remove(service);
        LOG.debug("Unbound WeatherService for tenant '{}'", service.getTenantId());
    }

    @Override
    public WeatherService resolve(String tenantId) {
        if (services.isEmpty()) {
            LOG.warn("No WeatherService instances registered");
            return null;
        }

        String target = tenantId != null ? tenantId : DEFAULT_TENANT;

        return services.stream()
                .filter(s -> target.equals(s.getTenantId()))
                .findFirst()
                .orElseGet(() -> services.stream()
                        .filter(s -> DEFAULT_TENANT.equals(s.getTenantId()))
                        .findFirst()
                        .orElse(services.get(0)));
    }
}
