package mt.softprealarm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class Notifications {
    public static final String CH_NIGHT = "night";
    public static final String CH_MORNING = "morning";
    public static final String CH_BED = "bedtime";
    public static final String CH_STATUS = "status";

    public static void channels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        NotificationChannel night = new NotificationChannel(CH_NIGHT, "Pre-alarm playing",
                NotificationManager.IMPORTANCE_LOW);
        night.setSound(null, null);
        night.enableVibration(false);
        night.setShowBadge(false);
        nm.createNotificationChannel(night);

        NotificationChannel morning = new NotificationChannel(CH_MORNING, "Morning check-in",
                NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(morning);

        NotificationChannel bed = new NotificationChannel(CH_BED, "Bedtime reminder",
                NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(bed);

        NotificationChannel status = new NotificationChannel(CH_STATUS, "App status",
                NotificationManager.IMPORTANCE_LOW);
        status.setSound(null, null);
        nm.createNotificationChannel(status);
    }

    static PendingIntent open(Context c, String extra) {
        Intent i = new Intent(c, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (extra != null) i.putExtra("page", extra);
        return PendingIntent.getActivity(c, extra == null ? 10 : 11, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent action(Context c, String act, int rc) {
        Intent i = new Intent(c, NotifActionReceiver.class).setAction(act);
        return PendingIntent.getBroadcast(c, rc, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static Notification night(Context c, String text) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, CH_NIGHT)
                : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Pre-alarm playing")
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(open(c, null))
                .addAction(new Notification.Action.Builder(null, "Stop", action(c, "stop", 21)).build());
        return b.build();
    }

    public static Notification sleep(Context c, String text) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, CH_NIGHT)
                : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Sleep Aid playing")
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(open(c, null))
                .addAction(new Notification.Action.Builder(null, "Stop", action(c, "stop", 21)).build());
        return b.build();
    }

    public static void morningCheckin(Context c, int playedMin) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, CH_MORNING)
                : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_menu_today)
                .setContentTitle("Good morning")
                .setContentText(playedMin > 0
                        ? "Your pre-alarm played " + playedMin + " min. How did you wake up?"
                        : "Your pre-alarm did not play. Tap to see why.")
                .setAutoCancel(true)
                .setContentIntent(open(c, "checkin"));
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(2002, b.build());
    }

    public static void bedtime(Context c, String nextText) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, CH_BED)
                : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Time to switch the night on")
                .setContentText(nextText)
                .setAutoCancel(true)
                .setContentIntent(open(c, null))
                .addAction(new Notification.Action.Builder(null, "Start night", action(c, "start", 22)).build());
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(2003, b.build());
    }

    public static void status(Context c, int id, String title, String text) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, CH_STATUS)
                : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open(c, null));
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(id, b.build());
    }
}
