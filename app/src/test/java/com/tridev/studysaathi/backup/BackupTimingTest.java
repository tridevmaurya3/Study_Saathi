package com.tridev.studysaathi.backup;
import org.junit.Test;
import java.time.*;
import static org.junit.Assert.*;
public class BackupTimingTest {
    @Test public void dailyAndWeeklyAndMonthlyAndCustom(){
        LocalDate last=LocalDate.of(2026,1,31);
        assertFalse(BackupTiming.isDue("Daily",2,last,last));
        assertTrue(BackupTiming.isDue("Daily",2,last,last.plusDays(1)));
        assertFalse(BackupTiming.isDue("Weekly",2,last,last.plusDays(6)));
        assertTrue(BackupTiming.isDue("Weekly",2,last,last.plusDays(7)));
        assertFalse(BackupTiming.isDue("Monthly",2,last,last.plusDays(27)));
        assertTrue(BackupTiming.isDue("Monthly",2,last,LocalDate.of(2026,2,28)));
        assertFalse(BackupTiming.isDue("Custom",3,last,last.plusDays(2)));
        assertTrue(BackupTiming.isDue("Custom",3,last,last.plusDays(3)));
        assertTrue(BackupTiming.isDue("Daily",2,null,last));
    }
    @Test public void selectedTimeRollsToNextDay(){
        ZonedDateTime now=ZonedDateTime.of(2026,12,18,16,0,0,0,ZoneId.of("Asia/Kolkata"));
        assertEquals(10L*3600000L,BackupTiming.delayMillis(now,2,0));
        assertEquals(3600000L,BackupTiming.delayMillis(now,17,0));
    }
}
