package com.assessment.core.models;

import com.assessment.core.services.WeatherService;
import com.assessment.core.services.WeatherServiceResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link WeatherModel}.
 *
 * Sling Models injection is bypassed by using reflection to set fields and
 * invoke @PostConstruct directly, keeping tests self-contained and fast.
 */
@ExtendWith(MockitoExtension.class)
class WeatherModelTest {

    @Mock
    private WeatherServiceResolver resolver;

    @Mock
    private WeatherService weatherService;

    @Test
    void weatherAvailable_whenServiceReturnsValidJson() throws Exception {
        when(resolver.resolve(anyString())).thenReturn(weatherService);
        when(weatherService.getForecast("London"))
                .thenReturn("{\"temperature\":\"15 °C\",\"wind\":\"10 km/h\",\"description\":\"Cloudy\"}");

        WeatherModel model = buildModel("London", resolver);

        assertTrue(model.isWeatherAvailable());
        assertEquals("London", model.getCity());
        assertNotNull(model.getWeatherData());
        assertEquals("15 °C", model.getWeatherData().getTemperature());
        assertEquals("10 km/h", model.getWeatherData().getWind());
        assertEquals("Cloudy", model.getWeatherData().getDescription());
    }

    @Test
    void weatherUnavailable_whenServiceReturnsNull() throws Exception {
        when(resolver.resolve(anyString())).thenReturn(weatherService);
        when(weatherService.getForecast(anyString())).thenReturn(null);

        WeatherModel model = buildModel("Bogota", resolver);

        assertFalse(model.isWeatherAvailable());
        assertNull(model.getWeatherData());
    }

    @Test
    void defaultCity_usedWhenNullCityConfigured() throws Exception {
        when(resolver.resolve(anyString())).thenReturn(weatherService);
        when(weatherService.getForecast("Bogota")).thenReturn(null);

        WeatherModel model = buildModel(null, resolver);

        assertEquals("Bogota", model.getCity());
    }

    @Test
    void weatherUnavailable_whenResolverReturnsNull() throws Exception {
        when(resolver.resolve(anyString())).thenReturn(null);

        WeatherModel model = buildModel("Tokyo", resolver);

        assertFalse(model.isWeatherAvailable());
    }

    @Test
    void noRawJsonExposed_onlyTypedFieldsAvailable() throws Exception {
        when(resolver.resolve(anyString())).thenReturn(weatherService);
        when(weatherService.getForecast("Paris"))
                .thenReturn("{\"temperature\":\"20 °C\",\"wind\":\"5 km/h\",\"description\":\"Sunny\"}");

        WeatherModel model = buildModel("Paris", resolver);

        assertTrue(model.isWeatherAvailable());
        assertEquals("20 °C", model.getWeatherData().getTemperature());

        // Confirm getWeatherJson() no longer exists on the model (compile-time check
        // is implicit — this verifies the interface contract at runtime).
        boolean hasRawJsonMethod = false;
        for (Method m : WeatherModel.class.getDeclaredMethods()) {
            if ("getWeatherJson".equals(m.getName())) {
                hasRawJsonMethod = true;
                break;
            }
        }
        assertFalse(hasRawJsonMethod, "getWeatherJson() must not exist on the refactored model");
    }

    @Test
    void weatherUnavailable_whenServiceReturnsEmptyString() throws Exception {
        when(resolver.resolve(anyString())).thenReturn(weatherService);
        when(weatherService.getForecast(anyString())).thenReturn("  ");

        WeatherModel model = buildModel("Berlin", resolver);

        assertFalse(model.isWeatherAvailable());
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    /**
     * Constructs a WeatherModel, injects fields via reflection, and invokes
     * the @PostConstruct init() method to simulate Sling Models lifecycle.
     */
    private static WeatherModel buildModel(String city, WeatherServiceResolver resolver)
            throws Exception {
        WeatherModel model = new WeatherModel();
        setField(model, "city", city);
        setField(model, "weatherServiceResolver", resolver);
        // currentPage is null — resolveTenantId() falls back to "default"
        invokeInit(model);
        return model;
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = findField(target.getClass(), name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static Field findField(Class<?> clazz, String name) throws NoSuchFieldException {
        try {
            return clazz.getDeclaredField(name);
        } catch (NoSuchFieldException e) {
            if (clazz.getSuperclass() != null) {
                return findField(clazz.getSuperclass(), name);
            }
            throw e;
        }
    }

    private static void invokeInit(WeatherModel model) throws Exception {
        Method init = WeatherModel.class.getDeclaredMethod("init");
        init.setAccessible(true);
        init.invoke(model);
    }
}
