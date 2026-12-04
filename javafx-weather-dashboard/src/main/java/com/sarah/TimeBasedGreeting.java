package com.sarah;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Objects;

/**
 * Generates time-based greeting messages using the current time or a supplied date and time.
 */
public class TimeBasedGreeting {

    /**
     * Returns a greeting based on the current hour in the specified timezone.
     *
     * @param zoneId the timezone used to determine the current hour
     * @return the greeting for the corresponding time range
     * @throws NullPointerException if {@code zoneId} is null
     */
    public String getGreeting(ZoneId zoneId) {
        Objects.requireNonNull(zoneId, "zoneId must not be null");
        return getGreeting(ZonedDateTime.now(zoneId));
    }

    /**
     * Returns a greeting based on the hour of the supplied date and time.
     *
     * @param dateTime the date and time whose hour determines the greeting
     * @return the greeting for the corresponding time range
     * @throws NullPointerException if {@code dateTime} is null
     */
    public String getGreeting(ZonedDateTime dateTime) {
        Objects.requireNonNull(dateTime, "dateTime must not be null");
        return getGreeting(dateTime.getHour());
    }

    /**
     * Returns whether the supplied local time falls in the evening period.
     *
     * @param dateTime the date and time to check
     * @return true when the hour is before 5 or after 16
     * @throws NullPointerException if {@code dateTime} is null
     */
    public boolean isEvening(ZonedDateTime dateTime) {
        Objects.requireNonNull(dateTime, "dateTime must not be null");
        return isEveningHour(dateTime.getHour());
    }

    /**
     * Returns a greeting based on the current hour in the system's timezone.
     *
     * @return the greeting for the corresponding time range
     */
    public String getGreeting() {
        return getGreeting(ZoneId.systemDefault());
    }

    /**
     * Returns a greeting based on the hour of the day.
     *
     * @param hour the hour in 24-hour format (0 through 23)
     * @return the greeting for the corresponding time range
     * @throws IllegalArgumentException if the hour is outside 0 through 23
     */
    public String getGreeting(int hour) {
        if (hour < 0 || hour > 23) {
            throw new IllegalArgumentException("Hour must be between 0 and 23");
        }
        if (hour >= 5 && hour <= 11) {
            return "Good morning! ( ˶´ ᵕ `˶ )";
        }
        if (!isEveningHour(hour)) {
            return "Good afternoon! ( ˶ˆ▽ˆ˵ )";
        }
        return "Good evening! (っ‸-)";
    }

    private boolean isEveningHour(int hour) {
        return hour < 5 || hour > 16;
    }
}
