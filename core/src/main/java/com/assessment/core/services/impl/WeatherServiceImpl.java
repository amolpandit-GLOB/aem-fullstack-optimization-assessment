package com.assessment.core.services.impl;

import com.assessment.core.services.WeatherService;
import com.assessment.core.services.WeatherServiceConfiguration;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.ConfigurationPolicy;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.metatype.annotations.Designate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Factory-scoped implementation of {@link WeatherService}.
 *
 * One OSGi factory configuration per tenant; the API key lives in the OSGi
 * config and is never exposed in source code or the frontend.
 *
 * Caching: a simple in-memory TTL cache per city. Stale data is served on
 * upstream failure so the component degrades gracefully. A production system
 * should replace this with a distributed cache — see DECISIONS.md.
 */
@Component(service = WeatherService.class, configurationPolicy = ConfigurationPolicy.REQUIRE)
@Designate(ocd = WeatherServiceConfiguration.class, factory = true)
public class WeatherServiceImpl implements WeatherService {

    private static final Logger LOG = LoggerFactory.getLogger(WeatherServiceImpl.class);

    private WeatherServiceConfiguration config;

    private final Map<String, String> valueCache = new ConcurrentHashMap<>();
    private final Map<String, Long> timestampCache = new ConcurrentHashMap<>();

    @Activate
    @Modified
    protected void activate(WeatherServiceConfiguration config) {
        this.config = config;
        valueCache.clear();
        timestampCache.clear();
        LOG.info("WeatherServiceImpl activated for tenant '{}'", config.tenantId());
    }

    @Override
    public String getForecast(String city) {
        if (city == null || city.isBlank()) {
            return null;
        }
        String cacheKey = city.trim().toLowerCase();

        if (isCacheValid(cacheKey)) {
            LOG.debug("Cache hit for city '{}' (tenant={})", city, config.tenantId());
            return valueCache.get(cacheKey);
        }

        return fetchAndCache(city, cacheKey);
    }

    private boolean isCacheValid(String cacheKey) {
        Long ts = timestampCache.get(cacheKey);
        return ts != null
                && (System.currentTimeMillis() - ts) < (long) config.cacheTtlSeconds() * 1_000;
    }

    private String fetchAndCache(String city, String cacheKey) {
        try {
            String encoded = URLEncoder.encode(city.trim(), StandardCharsets.UTF_8);
            String urlStr = String.format(config.apiEndpoint(), encoded);
            URL url = new URL(urlStr);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(config.connectTimeoutMs());
            conn.setReadTimeout(config.readTimeoutMs());

            String apiKey = config.apiKey();
            if (apiKey != null && !apiKey.isBlank()) {
                conn.setRequestProperty("X-Api-Key", apiKey);
            }

            int status = conn.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                LOG.warn("Weather API returned HTTP {} for city '{}' (tenant={})",
                        status, city, config.tenantId());
                return valueCache.get(cacheKey);
            }

            String json = new String(conn.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            valueCache.put(cacheKey, json);
            timestampCache.put(cacheKey, System.currentTimeMillis());
            return json;

        } catch (IOException e) {
            LOG.error("Weather API call failed for city '{}' (tenant={}): {}",
                    city, config.tenantId(), e.getMessage());
            return valueCache.get(cacheKey);
        }
    }

    @Override
    public String getTenantId() {
        return config.tenantId();
    }
}
