package com.assessment.core.services;

/**
 * Selects the appropriate {@link WeatherService} for a given tenant.
 * Decouples Sling Models from direct OSGi service list management.
 */
public interface WeatherServiceResolver {

    /**
     * Returns the {@link WeatherService} registered for {@code tenantId},
     * falling back to the "default" tenant if no exact match is found.
     * Returns {@code null} only when no service is registered at all.
     */
    WeatherService resolve(String tenantId);
}
