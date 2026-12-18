package com.tridev.studysaathi.backup;
import java.time.*;
/** Calendar rules independent of Android, for regression testing. */
public final class BackupTiming {
    private BackupTiming(){}
    public static long delayMillis(ZonedDateTime now,int hour,int minute){
        ZonedDateTime target=now.toLocalDate().atTime(hour,minute).atZone(now.getZone());
        if(!target.isAfter(now))target=target.plusDays(1);
        return Math.max(0,Duration.between(now,target).toMillis());
    }
    /** First selected calendar day on or after the supplied date; short months use their last day. */
    public static LocalDate calendarDate(String frequency,int weekday,int monthday,LocalDate from){
        if("Weekly".equals(frequency)){
            int day=Math.max(1,Math.min(7,weekday));
            return from.plusDays((day-from.getDayOfWeek().getValue()+7)%7);
        }
        int day=Math.max(1,Math.min(31,monthday));
        YearMonth month=YearMonth.from(from);
        LocalDate target=month.atDay(Math.min(day,month.lengthOfMonth()));
        if(target.isBefore(from)){
            month=month.plusMonths(1);
            target=month.atDay(Math.min(day,month.lengthOfMonth()));
        }
        return target;
    }
    public static boolean isCalendarDue(String frequency,int weekday,int monthday,LocalDate start,LocalDate previous,LocalDate today){
        LocalDate from=previous==null||previous.isBefore(start)?start:previous.plusDays(1);
        return !today.isBefore(calendarDate(frequency,weekday,monthday,from));
    }
    public static boolean isDue(String frequency,int customDays,LocalDate previous,LocalDate today){
        if(previous==null)return true;
        LocalDate due;
        switch(frequency){
            case "Weekly":due=previous.plusWeeks(1);break;
            case "Monthly":due=previous.plusMonths(1);break;
            case "Custom":due=previous.plusDays(Math.max(1,customDays));break;
            default:due=previous.plusDays(1);
        }
        return !today.isBefore(due);
    }
}
