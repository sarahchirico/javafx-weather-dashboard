package com.sarah;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.Test;

public class TimeBasedGreetingTest {

    @Test 
    public void returnsMorningGreeting() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        String result = greeting.getGreeting(9);

        assertEquals("Good morning! ( ˶´ ᵕ `˶ )", result);
    }

    @Test 
    public void returnsAfternoonGreeting() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        String result = greeting.getGreeting(14);

        assertEquals("Good afternoon! ( ˶ˆ▽ˆ˵ )", result);
    }

    @Test 
    public void returnsEveningGreeting() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        String result = greeting.getGreeting(20);

        assertEquals("Good evening! (っ‸-)", result);
    }

    @Test 
    public void returnsEveningGreetingAtMidnight() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        String result = greeting.getGreeting(0);

        assertEquals("Good evening! (っ‸-)", result);
    }

    @Test 
    public void returnsEveningGreetingBeforeMorning() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        String result = greeting.getGreeting(4);

        assertEquals("Good evening! (っ‸-)", result);
    }

    @Test 
    public void returnsMorningGreetingAtFive() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        String result = greeting.getGreeting(5);

        assertEquals("Good morning! ( ˶´ ᵕ `˶ )", result);
    }

    @Test 
    public void returnsAfternoonGreetingAtNoon() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        String result = greeting.getGreeting(12);

        assertEquals("Good afternoon! ( ˶ˆ▽ˆ˵ )", result);
    }

    @Test
    public void identifiesEveningForTheGreetingPeriod() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        assertEquals(true, greeting.isEvening(ZonedDateTime.parse("2026-11-30T04:00:00Z")));
        assertEquals(false, greeting.isEvening(ZonedDateTime.parse("2026-11-30T05:00:00Z")));
        assertEquals(false, greeting.isEvening(ZonedDateTime.parse("2026-11-30T16:00:00Z")));
        assertEquals(true, greeting.isEvening(ZonedDateTime.parse("2026-11-30T17:00:00Z")));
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

    @Test
    public void supportsZoneAndDateTimeOverloads() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();
        ZonedDateTime morning = ZonedDateTime.parse("2026-11-30T09:00:00Z");

        assertEquals("Good morning! ( ˶´ ᵕ `˶ )", greeting.getGreeting(morning));
        assertTrue(isGreeting(greeting.getGreeting(ZoneId.of("UTC"))));
        assertTrue(isGreeting(greeting.getGreeting()));
    }

    @Test
    public void rejectsNullTimeInputs() {
        TimeBasedGreeting greeting = new TimeBasedGreeting();

        assertThrows(NullPointerException.class, () -> greeting.getGreeting((ZoneId) null));
        assertThrows(NullPointerException.class, () -> greeting.getGreeting((ZonedDateTime) null));
        assertThrows(NullPointerException.class, () -> greeting.isEvening(null));
    }

    private boolean isGreeting(String value) {
        return value.equals("Good morning! ( ˶´ ᵕ `˶ )")
                || value.equals("Good afternoon! ( ˶ˆ▽ˆ˵ )")
                || value.equals("Good evening! (っ‸-)");
    }
}
