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
