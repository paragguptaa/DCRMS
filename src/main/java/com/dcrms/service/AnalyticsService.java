package com.dcrms.service;

import com.dcrms.model.Complaint;
import com.dcrms.repository.ComplaintRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Builds the KPI cards, category/monthly charts, and forecast for the admin analytics
 * dashboard. Extends the existing ComplaintService#getStatusStats/getCategoryStats
 * pattern rather than duplicating it - this class only adds what those don't cover
 * (duplicates, resolution time, monthly trend, forecast).
 */
@Service
public class AnalyticsService {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsService.class);
    private static final int TREND_MONTHS = 6;
    private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MMM yyyy");

    private final ComplaintRepository complaintRepository;
    private final ForecastClient forecastClient;

    public AnalyticsService(ComplaintRepository complaintRepository, ForecastClient forecastClient) {
        this.complaintRepository = complaintRepository;
        this.forecastClient = forecastClient;
    }

    public record Kpis(long total, long pending, long inProgress, long resolved,
                        long duplicateDetected, Double avgResolutionHours, double resolutionRatePercent) {}

    public record MonthPoint(String label, long count) {}

    public record ForecastView(List<MonthPoint> actual, List<MonthPoint> forecast, String message) {}

    /**
     * Scans every complaint - perfectly fine at this dataset's scale. If this ever needs
     * to run over a much larger table, this is the method to push into SQL aggregates
     * (COUNT/AVG queries) instead of the current in-memory pass.
     */
    public Kpis getKpis() {
        List<Complaint> all = complaintRepository.findAll();
        long total = all.size();
        long pending = all.stream().filter(c -> c.getStatus() == Complaint.Status.SUBMITTED
                || c.getStatus() == Complaint.Status.UNDER_REVIEW).count();
        long inProgress = all.stream().filter(c -> c.getStatus() == Complaint.Status.IN_PROGRESS).count();
        long resolved = all.stream().filter(c -> c.getStatus() == Complaint.Status.RESOLVED
                || c.getStatus() == Complaint.Status.CLOSED).count();
        long duplicateDetected = complaintRepository.countByDuplicateOfIsNotNull();

        OptionalDouble avgMinutes = all.stream()
                .filter(c -> c.getResolvedAt() != null)
                .mapToLong(c -> Duration.between(c.getCreatedAt(), c.getResolvedAt()).toMinutes())
                .average();
        Double avgResolutionHours = avgMinutes.isPresent()
                ? Math.round((avgMinutes.getAsDouble() / 60.0) * 10.0) / 10.0
                : null;

        double resolutionRate = total == 0 ? 0.0 : Math.round((resolved * 1000.0) / total) / 10.0;

        log.debug("Computed analytics KPIs for {} complaints", total);
        return new Kpis(total, pending, inProgress, resolved, duplicateDetected, avgResolutionHours, resolutionRate);
    }

    /** Complaint counts for each of the last TREND_MONTHS calendar months, oldest first. */
    public List<MonthPoint> getMonthlyTrend() {
        List<Complaint> all = complaintRepository.findAll();
        Map<YearMonth, Long> counts = all.stream()
                .collect(Collectors.groupingBy(c -> YearMonth.from(c.getCreatedAt()), Collectors.counting()));

        YearMonth current = YearMonth.from(LocalDate.now());
        List<MonthPoint> trend = new ArrayList<>();
        for (int i = TREND_MONTHS - 1; i >= 0; i--) {
            YearMonth month = current.minusMonths(i);
            trend.add(new MonthPoint(month.format(MONTH_LABEL), counts.getOrDefault(month, 0L)));
        }
        return trend;
    }

    /** Forecasts the next couple of months from the monthly trend, or explains why it can't. */
    public ForecastView getForecast() {
        List<MonthPoint> actual = getMonthlyTrend();
        List<Long> counts = actual.stream().map(MonthPoint::count).toList();

        // Require actual complaint activity, not just calendar months with zero counts.
        long monthsWithData = counts.stream().filter(c -> c > 0).count();
        if (monthsWithData < 3) {
            return new ForecastView(actual, List.of(), "Insufficient historical data for reliable forecasting.");
        }

        ForecastClient.ForecastResponse response = forecastClient.forecast(counts);
        if (response.insufficientData()) {
            return new ForecastView(actual, List.of(), "Insufficient historical data for reliable forecasting.");
        }

        List<MonthPoint> forecastPoints = response.points().stream()
                .map(p -> new MonthPoint(p.month(), Math.round(p.predictedCount())))
                .toList();
        String message = response.fromPythonService()
                ? "Forecast generated by the ML/DS service."
                : "Forecast estimated locally (simple linear trend) - the DS service was unavailable.";
        return new ForecastView(actual, forecastPoints, message);
    }
}
