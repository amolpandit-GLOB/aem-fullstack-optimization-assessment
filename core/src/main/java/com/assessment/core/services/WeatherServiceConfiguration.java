package com.assessment.core.services;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@ObjectClassDefinition(
        name = "Assessment - Weather Service Configuration",
        description = "Tenant-scoped configuration for the Weather API integration")
public @interface WeatherServiceConfiguration {

    @AttributeDefinition(name = "Tenant ID",
            description = "Unique tenant identifier used to select the correct service instance")
    String tenantId() default "default";

    @AttributeDefinition(name = "API Endpoint",
            description = "Weather API URL template. Use %s as city placeholder.")
    String apiEndpoint() default "https://goweather.xyz/weather/%s";

    @AttributeDefinition(name = "API Key",
            description = "Secret API key — never expose in source code or frontend",
            type = AttributeType.PASSWORD)
    String apiKey() default "";

    @AttributeDefinition(name = "Cache TTL (seconds)",
            description = "How long weather responses are cached server-side")
    int cacheTtlSeconds() default 300;

    @AttributeDefinition(name = "Connect Timeout (ms)")
    int connectTimeoutMs() default 5000;

    @AttributeDefinition(name = "Read Timeout (ms)")
    int readTimeoutMs() default 10000;
}
