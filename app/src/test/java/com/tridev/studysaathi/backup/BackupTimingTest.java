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
    @Test public void calendarSchedulesCatchUpAndClampShortMonth(){
        LocalDate monday=LocalDate.of(2026,12,21);
        assertEquals(monday,BackupTiming.calendarDate("Weekly",1,1,monday.minusDays(3)));
        assertFalse(BackupTiming.isCalendarDue("Weekly",1,1,monday,null,monday.minusDays(1)));
        assertTrue(BackupTiming.isCalendarDue("Weekly",1,1,monday,null,monday.plusDays(1)));
        assertFalse(BackupTiming.isCalendarDue("Weekly",1,1,monday,monday.plusDays(1),monday.plusDays(6)));
        assertTrue(BackupTiming.isCalendarDue("Weekly",1,1,monday,monday.plusDays(1),monday.plusDays(7)));
        LocalDate jan=LocalDate.of(2026,1,31);
        LocalDate feb=LocalDate.of(2026,2,28);
        assertEquals(feb,BackupTiming.calendarDate("Monthly",1,31,jan.plusDays(1)));
        assertEquals(LocalDate.of(2026,3,31),BackupTiming.calendarDate("Monthly",1,31,feb.plusDays(1)));
        assertFalse(BackupTiming.isCalendarDue("Monthly",1,31,jan,jan,feb.minusDays(1)));
        assertTrue(BackupTiming.isCalendarDue("Monthly",1,31,jan,jan,feb));
    }
    @Test public void selectedTimeRollsToNextDay(){
        ZonedDateTime now=ZonedDateTime.of(2026,12,18,16,0,0,0,ZoneId.of("Asia/Kolkata"));
        assertEquals(10L*3600000L,BackupTiming.delayMillis(now,2,0));
        assertEquals(3600000L,BackupTiming.delayMillis(now,17,0));
    }
}
