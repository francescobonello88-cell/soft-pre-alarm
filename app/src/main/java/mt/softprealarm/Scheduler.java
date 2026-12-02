package mt.softprealarm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.json.JSONArray;

import java.util.Calendar;

public class Scheduler {
    static final int RC_NIGHT = 4001;
    static final int RC_SHOW = 4002;
    static final int RC_BED = 4003;

    static PendingIntent nightPi(Context c) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction("night");
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c, RC_NIGHT, i, flags);
    }

    static PendingIntent bedPi(Context c) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction("bedtime");
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c, RC_BED, i, flags);
    }

    public static boolean exactAllowed(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return false;
        if (Build.VERSION.SDK_INT >= 31) return am.canScheduleExactAlarms();
        return true;
    }

    /** Next moment the pre-alarm should start, or -1 if the night is off. */
    public static long nextTrigger(Context c) {
        if (!Cfg.armed(c)) return -1;
        int alarmMin = Cfg.alarmMin(c);
        int pre = Cfg.preMin(c);
        long now = System.currentTimeMillis();
        Calendar base = Calendar.getInstance();
        for (int i = 0; i < 9; i++) {
            Calendar d = (Calendar) base.clone();
            d.add(Calendar.DAY_OF_YEAR, i);
            d.set(Calendar.HOUR_OF_DAY, alarmMin / 60);
            d.set(Calendar.MINUTE, alarmMin % 60);
            d.set(Calendar.SECOND, 0);
            d.set(Calendar.MILLISECOND, 0);
            long trigger = d.getTimeInMillis() - pre * 60000L;
            if (trigger > now + 4000 && Cfg.isDaySelected(c, d.get(Calendar.DAY_OF_WEEK))) return trigger;
        }
        return -1;
    }

    public static void armNight(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = nightPi(c);
        long t = nextTrigger(c);
        am.cancel(pi);
        if (t <= 0) return;
        try {
            if (exactAllowed(c)) {
                Intent show = new Intent(c, MainActivity.class);
                PendingIntent showPi = PendingIntent.getActivity(c, RC_SHOW, show,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(t, showPi), pi);
            } else {
                am.setWindow(AlarmManager.RTC_WAKEUP, t, 10 * 60000L, pi);
            }
        } catch (Exception e) {
            try { am.setWindow(AlarmManager.RTC_WAKEUP, t, 10 * 60000L, pi); } catch (Exception ignored) { }
        }
    }

    public static void armBedtime(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = bedPi(c);
        am.cancel(pi);
        if (!Cfg.bedtimeOn(c)) return;
        Calendar d = Calendar.getInstance();
        d.set(Calendar.HOUR_OF_DAY, Cfg.bedtimeMin(c) / 60);
        d.set(Calendar.MINUTE, Cfg.bedtimeMin(c) % 60);
        d.set(Calendar.SECOND, 0);
        d.set(Calendar.MILLISECOND, 0);
        if (d.getTimeInMillis() <= System.currentTimeMillis()) d.add(Calendar.DAY_OF_YEAR, 1);
        try {
            if (exactAllowed(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, d.getTimeInMillis(), pi);
            else am.setWindow(AlarmManager.RTC_WAKEUP, d.getTimeInMillis(), 15 * 60000L, pi);
        } catch (Exception ignored) { }
    }

    public static void rearmAll(Context c) {
        armNight(c);
        armBedtime(c);
    }

    /** Human text for the next pre-alarm, e.g. "Thu 06:25". */
    public static String describeNext(Context c) {
        long t = nextTrigger(c);
        if (t <= 0) return "Night is off";
        Calendar d = Calendar.getInstance();
        d.setTimeInMillis(t);
        String[] names = {"", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
        return names[d.get(Calendar.DAY_OF_WEEK)] + " " + Cfg.hhmm(d.get(Calendar.HOUR_OF_DAY) * 60 + d.get(Calendar.MINUTE));
    }

    public static long bedtimeNext(Context c) {
        Calendar d = Calendar.getInstance();
        d.set(Calendar.HOUR_OF_DAY, Cfg.bedtimeMin(c) / 60);
        d.set(Calendar.MINUTE, Cfg.bedtimeMin(c) % 60);
        d.set(Calendar.SECOND, 0);
        d.set(Calendar.MILLISECOND, 0);
        if (d.getTimeInMillis() <= System.currentTimeMillis()) d.add(Calendar.DAY_OF_YEAR, 1);
        return d.getTimeInMillis();
    }
}
