package com.sarah;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

public class TimeBasedGreetingTest {

    @Test 
    public void returnsMorningGreeting() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        String result = greeting.getGreeting(9);

        assertEquals("Good morning! ◝(ᵔᵕᵔ)◜", result);
    }

    @Test 
    public void returnsAfternoonGreeting() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        String result = greeting.getGreeting(14);

        assertEquals("Good afternoon! ٩(^ᗜ^ )و", result);
    }

    @Test 
    public void returnsEveningGreeting() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        String result = greeting.getGreeting(20);

        assertEquals("Good evening! ᶻ z 𐰁 (っ‸-)", result);
    }

    @Test 
    public void returnsEveningGreetingAtMidnight() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        String result = greeting.getGreeting(0);

        assertEquals("Good evening! ᶻ z 𐰁 (っ‸-)", result);
    }

    @Test 
    public void returnsEveningGreetingBeforeMorning() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        String result = greeting.getGreeting(4);

        assertEquals("Good evening! ᶻ z 𐰁 (っ‸-)", result);
    }

    @Test 
    public void returnsMorningGreetingAtFive() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        String result = greeting.getGreeting(5);

        assertEquals("Good morning! ◝(ᵔᵕᵔ)◜", result);
    }

    @Test 
    public void returnsAfternoonGreetingAtNoon() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        String result = greeting.getGreeting(12);

        assertEquals("Good afternoon! ٩(^ᗜ^ )و", result);
    }

    @Test 
    public void throwsExceptionForNegativeHour() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        assertThrows(IllegalArgumentException.class, () -> {
            greeting.getGreeting(-1);
        });
    }

    @Test 
    public void throwsExceptionForHourAboveTwentyThree() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        assertThrows(IllegalArgumentException.class, () -> {
            greeting.getGreeting(24);
        });
    }
}
