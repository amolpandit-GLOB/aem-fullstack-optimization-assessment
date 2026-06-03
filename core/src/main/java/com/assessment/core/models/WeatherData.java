package com.assessment.core.models;

/**
 * Immutable value object carrying parsed weather fields.
 * Only the fields consumed by the HTL template are surfaced here; raw JSON
 * is never passed to the view layer.
 */
public final class WeatherData {

    private final String temperature;
    private final String wind;
    private final String description;

    public WeatherData(String temperature, String wind, String description) {
        this.temperature = temperature != null ? temperature : "";
        this.wind = wind != null ? wind : "";
        this.description = description != null ? description : "";
    }

    public String getTemperature() {
        return temperature;
    }

    public String getWind() {
        return wind;
    }

    public String getDescription() {
        return description;
    }
}
