package com.sarah;

public class TimeBasedGreeting {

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
            return "Good morning! ◝(ᵔᵕᵔ)◜";
        }
        if (hour >= 12 && hour <= 16) {
            return "Good afternoon! ٩(^ᗜ^ )و";
        }
        return "Good evening! ᶻ z 𐰁 (っ‸-)";
    }
}
