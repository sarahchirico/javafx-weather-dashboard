package com.sarah;

import static org.junit.Assert.assertEquals;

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
}
