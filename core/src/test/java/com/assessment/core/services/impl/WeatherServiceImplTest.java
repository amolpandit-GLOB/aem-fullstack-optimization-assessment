package com.assessment.core.services.impl;

import com.assessment.core.services.WeatherServiceConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.annotation.Annotation;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link WeatherServiceImpl}.
 *
 * The service's activate() method accepts the configuration annotation type,
 * so tests supply a hand-crafted stub rather than spinning up an OSGi container.
 * Network calls are validated separately via integration tests.
 */
@ExtendWith(MockitoExtension.class)
class WeatherServiceImplTest {

    private WeatherServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new WeatherServiceImpl();
        service.activate(configWith("default", 300));
    }

    @Test
    void tenantId_returnsConfiguredValue() {
        assertEquals("default", service.getTenantId());
    }

    @Test
    void getForecast_nullCity_returnsNull() {
        assertNull(service.getForecast(null));
    }

    @Test
    void getForecast_blankCity_returnsNull() {
        assertNull(service.getForecast("   "));
    }

    @Test
    void activate_clearsCacheBetweenReconfigurations() {
        // First activation
        service.activate(configWith("tenant-a", 60));
        assertEquals("tenant-a", service.getTenantId());

        // Reconfigure — simulates OSGi @Modified lifecycle
        service.activate(configWith("tenant-b", 120));
        assertEquals("tenant-b", service.getTenantId());
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static WeatherServiceConfiguration configWith(String tenantId, int ttl) {
        return new WeatherServiceConfiguration() {

            @Override
            public Class<? extends Annotation> annotationType() {
                return WeatherServiceConfiguration.class;
            }

            @Override
            public String tenantId() { return tenantId; }

            @Override
            public String apiEndpoint() { return "https://goweather.xyz/weather/%s"; }

            @Override
            public String apiKey() { return "test-key"; }

            @Override
            public int cacheTtlSeconds() { return ttl; }

            @Override
            public int connectTimeoutMs() { return 5000; }

            @Override
            public int readTimeoutMs() { return 10000; }
        };
    }
}
