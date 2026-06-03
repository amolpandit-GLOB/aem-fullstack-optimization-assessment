package com.assessment.core.services.impl;

import com.assessment.core.services.WeatherService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WeatherServiceResolverImplTest {

    @Mock
    private WeatherService defaultService;

    @Mock
    private WeatherService acmeService;

    private WeatherServiceResolverImpl resolver;

    @BeforeEach
    void setUp() {
        resolver = new WeatherServiceResolverImpl();
        lenient().when(defaultService.getTenantId()).thenReturn("default");
        lenient().when(acmeService.getTenantId()).thenReturn("acme");
    }

    @Test
    void resolve_noServicesRegistered_returnsNull() {
        assertNull(resolver.resolve("default"));
    }

    @Test
    void resolve_exactTenantMatch_returnsCorrectService() {
        resolver.bindWeatherService(defaultService);
        resolver.bindWeatherService(acmeService);

        assertSame(acmeService, resolver.resolve("acme"));
    }

    @Test
    void resolve_unknownTenant_fallsBackToDefault() {
        resolver.bindWeatherService(defaultService);
        resolver.bindWeatherService(acmeService);

        assertSame(defaultService, resolver.resolve("unknown-tenant"));
    }

    @Test
    void resolve_nullTenant_fallsBackToDefault() {
        resolver.bindWeatherService(defaultService);

        assertSame(defaultService, resolver.resolve(null));
    }

    @Test
    void resolve_unknownTenantNoDefault_returnsFirstRegistered() {
        resolver.bindWeatherService(acmeService);

        assertSame(acmeService, resolver.resolve("unknown-tenant"));
    }

    @Test
    void unbind_removesService() {
        resolver.bindWeatherService(defaultService);
        resolver.bindWeatherService(acmeService);
        resolver.unbindWeatherService(acmeService);

        assertSame(defaultService, resolver.resolve("acme"));
    }
}
