"""
Simple, transparent forecasting for monthly complaint volume.

Deliberately NOT a black-box model: a least-squares linear trend over recent months.
This is explainable in a viva ("why did you pick this method") and matches the
Java-side fallback (ForecastClient.linearTrendFallback) so behaviour is consistent
whether or not this Python service is reachable.
"""
import numpy as np
import pandas as pd


def forecast_next_periods(monthly_counts: list[float], periods: int = 2) -> list[float]:
    """
    Fits a linear trend to `monthly_counts` (oldest first) and projects `periods`
    months forward. Predictions are floored at 0 (complaint counts can't be negative).
    """
    series = pd.Series(monthly_counts, dtype=float)
    x = np.arange(len(series))
    y = series.to_numpy()

    # Least-squares fit: y = slope*x + intercept
    slope, intercept = np.polyfit(x, y, 1)

    predictions = []
    for i in range(1, periods + 1):
        next_x = len(series) - 1 + i
        predicted = max(0.0, slope * next_x + intercept)
        predictions.append(round(float(predicted), 1))
    return predictions
