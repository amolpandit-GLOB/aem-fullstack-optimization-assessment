package com.assessment.core.services;

/**
 * Provides server-side weather data. Each registered instance is scoped to a tenant.
 * Implementations must cache responses to avoid repeated upstream calls.
 */
public interface WeatherService {

    /**
     * Returns a weather JSON string for the given city, or {@code null} when the
     * upstream call fails and no cached value is available.
     */
    String getForecast(String city);

    /**
     * Returns the tenant identifier this service instance is configured for.
     * Used by {@link WeatherServiceResolver} to select the correct instance.
     */
    String getTenantId();
}
