package mt.softprealarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String act = i.getAction();
        if ("bedtime".equals(act)) {
            Scheduler.armBedtime(c);
            Calendar tomorrow = Calendar.getInstance();
            tomorrow.add(Calendar.DAY_OF_YEAR, 1);
            if (Cfg.autoStart(c) && Cfg.isDaySelected(c, tomorrow.get(Calendar.DAY_OF_WEEK))) {
                Cfg.setArmed(c, true);
                Scheduler.armNight(c);
            }
            WidgetProvider.updateAll(c);
            if (Cfg.armed(c)) {
                Notifications.bedtime(c, "Your pre-alarm starts " + Scheduler.describeNext(c)
                        + ". It is already switched on.");
            } else {
                Notifications.bedtime(c, "Tomorrow is not a pre-alarm day. Open the app to change the days.");
            }
            return;
        }

        // the pre-alarm moment
        Intent svc = new Intent(c, NightService.class).setAction(NightService.A_PLAY);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(svc);
            else c.startService(svc);
        } catch (Exception e) {
            Notifications.status(c, 2011, "Pre-alarm could not start",
                    "Android blocked the app from starting in the background. Open Soft Pre-Alarm and switch the night on by hand.");
            Cfg.put(c, "lastIssue", "Android blocked the app from starting in the background. Open the app and switch the night on by hand.");
        }
        WidgetProvider.updateAll(c);
    }
}
