package com.assessment.core.models;

import com.assessment.core.services.WeatherService;
import com.assessment.core.services.WeatherServiceResolver;
import javax.annotation.PostConstruct;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.injectorspecific.OSGiService;
import org.apache.sling.models.annotations.injectorspecific.SlingObject;
import org.apache.sling.models.annotations.injectorspecific.ValueMapValue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sling Model for the Weather component.
 *
 * Uses only org.apache.sling.* APIs — no com.day.cq.wcm.api imports.
 * This prevents the bundle from generating a versioned Import-Package
 * constraint on com.day.cq.wcm.api that can mismatch the running AEM
 * instance and leave the bundle stuck in INSTALLED state.
 *
 * Page title and tenant ID are resolved by walking the resource tree,
 * which works identically on AEM 6.5 and AEM as a Cloud Service.
 */
@Model(adaptables = SlingHttpServletRequest.class,
       defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL)
public class WeatherModel {

    private static final Logger LOG = LoggerFactory.getLogger(WeatherModel.class);
    private static final String DEFAULT_CITY = "Bogota";
    private static final String DEFAULT_TITLE = "Weather Page";
    private static final String JCR_CONTENT = "jcr:content";
    private static final String JCR_TITLE   = "jcr:title";
    private static final String TENANT_ID   = "tenantId";

    @ValueMapValue
    private String city;

    @SlingObject
    private Resource resource;

    @OSGiService
    private WeatherServiceResolver weatherServiceResolver;

    private String resolvedCity;
    private WeatherData weatherData;
    private String pageTitle;

    @PostConstruct
    protected void init() {
        resolvedCity = (city != null && !city.isBlank()) ? city.trim() : DEFAULT_CITY;
        pageTitle    = resolvePageTitle();

        String tenantId = resolveTenantId();
        WeatherService service = weatherServiceResolver != null
                ? weatherServiceResolver.resolve(tenantId)
                : null;

        if (service == null) {
            LOG.warn("No WeatherService available for tenant '{}' — weather data unavailable", tenantId);
            return;
        }

        String json = service.getForecast(resolvedCity);
        if (json != null && !json.isBlank()) {
            weatherData = parseWeatherJson(json);
        } else {
            LOG.warn("No weather data returned for city '{}' (tenant='{}')", resolvedCity, tenantId);
        }
    }

    /**
     * Walks up the resource tree to find the nearest jcr:content node and
     * reads its jcr:title. This gives the page title without requiring
     * com.day.cq.wcm.api.Page on the import graph.
     */
    private String resolvePageTitle() {
        Resource r = resource;
        while (r != null) {
            if (JCR_CONTENT.equals(r.getName())) {
                String title = r.getValueMap().get(JCR_TITLE, String.class);
                if (title != null && !title.isBlank()) {
                    return title;
                }
            }
            r = r.getParent();
        }
        return DEFAULT_TITLE;
    }

    /**
     * Walks up the resource tree looking for a tenantId property.
     * Setting tenantId on the site-root jcr:content node is sufficient
     * for all pages below it to inherit the correct tenant.
     */
    private String resolveTenantId() {
        Resource r = resource;
        while (r != null) {
            String tenant = r.getValueMap().get(TENANT_ID, String.class);
            if (tenant != null && !tenant.isBlank()) {
                return tenant;
            }
            r = r.getParent();
        }
        return "default";
    }

    private WeatherData parseWeatherJson(String json) {
        return new WeatherData(
                extractStringField(json, "temperature"),
                extractStringField(json, "wind"),
                extractStringField(json, "description"));
    }

    private String extractStringField(String json, String field) {
        String key = "\"" + field + "\"";
        int keyIdx = json.indexOf(key);
        if (keyIdx < 0) return "";
        int colon = json.indexOf(':', keyIdx + key.length());
        if (colon < 0) return "";
        int start = colon + 1;
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) start++;
        if (start >= json.length()) return "";
        if (json.charAt(start) == '"') {
            int end = json.indexOf('"', start + 1);
            return end > start ? json.substring(start + 1, end) : "";
        }
        int end = start;
        while (end < json.length() && json.charAt(end) != ',' && json.charAt(end) != '}') end++;
        return json.substring(start, end).trim();
    }

    public String getCity()            { return resolvedCity; }
    public WeatherData getWeatherData(){ return weatherData; }
    public boolean isWeatherAvailable(){ return weatherData != null; }
    public String getPageTitle()       { return pageTitle; }
}
