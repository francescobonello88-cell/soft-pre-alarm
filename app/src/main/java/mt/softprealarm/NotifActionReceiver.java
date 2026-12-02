package mt.softprealarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class NotifActionReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String act = i.getAction();
        if ("stop".equals(act)) {
            Intent svc = new Intent(c, NightService.class).setAction(NightService.A_STOP);
            try {
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(svc);
                else c.startService(svc);
            } catch (Exception ignored) { }
        } else if ("start".equals(act)) {
            Cfg.setArmed(c, true);
            Scheduler.armNight(c);
            WidgetProvider.updateAll(c);
            Intent svc = new Intent(c, NightService.class).setAction(NightService.A_PLAY);
            try {
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(svc);
                else c.startService(svc);
            } catch (Exception ignored) { }
        }
    }
}
