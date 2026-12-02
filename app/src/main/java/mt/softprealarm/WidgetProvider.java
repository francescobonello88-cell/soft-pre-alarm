package mt.softprealarm;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

public class WidgetProvider extends AppWidgetProvider {

    public static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        ComponentName cn = new ComponentName(c, WidgetProvider.class);
        int[] ids = m.getAppWidgetIds(cn);
        for (int id : ids) m.updateAppWidget(id, build(c));
    }

    static RemoteViews build(Context c) {
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget);
        boolean armed = Cfg.armed(c);
        if (armed) {
            rv.setTextViewText(R.id.wSub, "Next " + Scheduler.describeNext(c));
            rv.setTextViewText(R.id.wButton, "Stop night");
        } else {
            rv.setTextViewText(R.id.wSub, "Alarm " + Cfg.hhmm(Cfg.alarmMin(c)) + " · night off");
            rv.setTextViewText(R.id.wButton, "Start night");
        }
        Intent toggle = new Intent(c, WidgetProvider.class).setAction("mt.softprealarm.WIDGET_TOGGLE");
        PendingIntent pi = PendingIntent.getBroadcast(c, 5001, toggle,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.wButton, pi);

        Intent open = new Intent(c, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(c, 5002, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.wTitle, openPi);
        return rv;
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, build(c));
    }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        if ("mt.softprealarm.WIDGET_TOGGLE".equals(i.getAction())) {
            boolean armed = Cfg.armed(c);
            Cfg.setArmed(c, !armed);
            Scheduler.armNight(c);
            updateAll(c);
        }
    }
}
