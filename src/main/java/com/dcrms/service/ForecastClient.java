package com.dcrms.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Calls the Python data-science service (see /ml-service, /forecast) to project the next
 * few months of complaint volume from historical monthly counts. If the service is
 * unreachable, falls back to a simple in-JVM linear trend so the dashboard still works
 * without the Python process running - but with at least 3 months of real history, and
 * the result is always labelled as a forecast, never presented as fact.
 */
@Service
public class ForecastClient {

    private static final Logger log = LoggerFactory.getLogger(ForecastClient.class);
    private static final int MIN_MONTHS_REQUIRED = 3;
    private static final int MONTHS_TO_FORECAST = 2;

    private final RestClient restClient;

    public ForecastClient(@Value("${dcrms.ml.service-url}") String serviceUrl) {
        this.restClient = RestClient.builder().baseUrl(serviceUrl).build();
    }

    public record ForecastPoint(String month, double predictedCount) {}

    public record ForecastResponse(List<ForecastPoint> points, boolean insufficientData, boolean fromPythonService) {}

    @SuppressWarnings("unchecked")
    public ForecastResponse forecast(List<Long> monthlyCounts) {
        if (monthlyCounts.size() < MIN_MONTHS_REQUIRED) {
            return new ForecastResponse(List.of(), true, false);
        }

        try {
            Map<String, Object> body = Map.of("monthlyCounts", monthlyCounts, "periods", MONTHS_TO_FORECAST);
            Map<String, Object> response = restClient.post()
                    .uri("/forecast")
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);

            if (response != null && response.get("predictions") instanceof List<?> predictions) {
                List<ForecastPoint> points = new ArrayList<>();
                int i = 1;
                for (Object p : predictions) {
                    double value = p instanceof Number n ? n.doubleValue() : 0.0;
                    points.add(new ForecastPoint("+" + i + "mo", value));
                    i++;
                }
                return new ForecastResponse(points, false, true);
            }
        } catch (RuntimeException e) {
            log.warn("Forecast service call failed ({}), using local linear-trend fallback", e.getMessage());
        }

        return new ForecastResponse(linearTrendFallback(monthlyCounts), false, false);
    }

    /** Simple least-squares linear trend over the recent months - a transparent, explainable fallback. */
    private List<ForecastPoint> linearTrendFallback(List<Long> monthlyCounts) {
        int n = monthlyCounts.size();
        double sumX = 0, sumY = 0, sumXY = 0, sumX2 = 0;
        for (int i = 0; i < n; i++) {
            sumX += i;
            sumY += monthlyCounts.get(i);
            sumXY += i * monthlyCounts.get(i);
            sumX2 += (double) i * i;
        }
        double denominator = (n * sumX2 - sumX * sumX);
        double slope = denominator == 0 ? 0 : (n * sumXY - sumX * sumY) / denominator;
        double intercept = (sumY - slope * sumX) / n;

        List<ForecastPoint> points = new ArrayList<>();
        for (int i = 1; i <= MONTHS_TO_FORECAST; i++) {
            double predicted = Math.max(0, intercept + slope * (n - 1 + i));
            points.add(new ForecastPoint("+" + i + "mo", Math.round(predicted * 10.0) / 10.0));
        }
        return points;
    }
}
