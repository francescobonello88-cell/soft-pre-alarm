package mt.softprealarm;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.AssetFileDescriptor;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class NightService extends Service {
    private static final String TAG = "SPA";
    public static final String ACT = "act";
    public static final String A_PLAY = "play";
    public static final String A_STOP = "stop";
    public static final String A_PREVIEW = "preview";
    public static final String A_SOUND = "sound";
    public static final String A_SLEEP = "sleep";
    public static final String A_ROOM = "room";
    public static final String EX_MIX = "mix";
    public static final String EX_SOUND = "sound";
    public static final String EX_MIN = "min";
    public static final String EX_LEVEL = "level";

    static final int NOTIF_ID = 1001;
    static final String MODE_NIGHT = "night";
    static final String MODE_PREVIEW = "preview";
    static final String MODE_ROOM = "room";
    static final String MODE_SLEEP = "sleep";
    static final String MODE_SOUND = "sound";

    static class Slot {
        String id;
        long startMs, endMs;
        int level;
        MediaPlayer mp;
    }

    private final Handler h = new Handler(Looper.getMainLooper());
    private final List<Slot> slots = new ArrayList<>();
    private String mode = null;
    private long startElapsed, totalMs;
    private boolean useRamp;
    private AudioManager am;
    private PowerManager.WakeLock wl;
    private int origVol = -1, targetVol = -1;
    private boolean volumeTouched, userChangedVol;
    private int lastRemaining = -1;
    private long lastNotif;
    private TextToSpeech tts;
    private boolean ttsReady;
    private int preMin;
    private boolean finished;
    private String issue = null;

    @Override
    public void onCreate() {
        super.onCreate();
        am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        Notifications.channels(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String act = intent == null ? null : intent.getAction();
        if (act == null) act = A_STOP;
        // Android requires a foreground notification as soon as the service starts.
        foreground(Notifications.night(this, "Pre-alarm"));
        try {
            switch (act) {
                case A_PLAY:
                    startNight();
                    break;
                case A_PREVIEW:
                    startPreview(intent.getStringExtra(EX_MIX));
                    break;
                case A_SOUND:
                    startSound(intent.getStringExtra(EX_SOUND), intent.getIntExtra(EX_LEVEL, 100));
                    break;
                case A_ROOM:
                    startRoom(intent.getStringExtra(EX_MIX));
                    break;
                case A_SLEEP:
                    startSleep(intent.getStringExtra(EX_SOUND), intent.getIntExtra(EX_MIN, 60));
                    break;
                case A_STOP:
                default:
                    stopEverything(true);
                    break;
            }
        } catch (Exception e) {
            Log.e(TAG, "start failed", e);
            issue = "The app could not start the sound: " + e.getClass().getSimpleName();
            Cfg.put(this, "lastIssue", issue);
            stopEverything(false);
            Notifications.status(this, 2010, "Pre-alarm problem", issue);
        }
        return START_NOT_STICKY;
    }

    // ---------- setup helpers ----------

    private void foreground(Notification n) {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    private void holdWake(long ms) {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm == null) return;
        wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SPA:night");
        wl.setReferenceCounted(false);
        wl.acquire(ms);
    }

    private MediaPlayer player(String id) throws Exception {
        MediaPlayer mp = new MediaPlayer();
        String path = Cfg.customPath(this, id);
        if (path != null) {
            mp.setDataSource(path);
        } else {
            AssetFileDescriptor afd = getAssets().openFd("sounds/" + id + ".ogg");
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
        }
        mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
        mp.setLooping(true);
        mp.prepare();
        mp.setVolume(0f, 0f);
        return mp;
    }

    private boolean externalAudio() {
        if (am == null) return false;
        AudioDeviceInfo[] devs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
        for (AudioDeviceInfo d : devs) {
            int t = d.getType();
            if (t == AudioDeviceInfo.TYPE_WIRED_HEADSET || t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                    || t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                    || t == AudioDeviceInfo.TYPE_USB_HEADSET || t == AudioDeviceInfo.TYPE_USB_DEVICE
                    || t == AudioDeviceInfo.TYPE_BLE_HEADSET || t == AudioDeviceInfo.TYPE_BLE_SPEAKER
                    || t == AudioDeviceInfo.TYPE_HEARING_AID) return true;
        }
        return false;
    }

    private void applyBaseVolume() {
        if (am == null) return;
        if (externalAudio()) return; // sound goes to the speaker/headphones, leave the phone volume alone
        try {
            origVol = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            targetVol = Math.max(1, Math.round(Cfg.baseVolume(this) / 100f * max));
            am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0);
            volumeTouched = true;
        } catch (Exception e) {
            issue = "The app could not change the media volume. Allow it to control volume, or raise the volume by hand.";
        }
    }

    private void restoreVolume() {
        if (!volumeTouched || am == null || origVol < 0) return;
        if (userChangedVol) return; // the person pressed the buttons, their choice stays
        try { am.setStreamVolume(AudioManager.STREAM_MUSIC, origVol, 0); } catch (Exception ignored) { }
        volumeTouched = false;
    }

    private void checkUserVolume() {
        if (!volumeTouched || userChangedVol || am == null) return;
        try {
            if (am.getStreamVolume(AudioManager.STREAM_MUSIC) != targetVol) userChangedVol = true;
        } catch (Exception ignored) { }
    }

    // ---------- modes ----------

    private void startNight() {
        stopAudioOnly();
        preMin = Cfg.preMin(this);
        JSONArray mix = Cfg.mix(this);
        buildSlots(mix, preMin * 60000L, 1.0);
        totalMs = preMin * 60000L;
        useRamp = true;
        mode = MODE_NIGHT;
        finished = false;
        issue = null;
        startElapsed = SystemClock.elapsedRealtime();
        lastRemaining = -1;
        lastNotif = 0;
        applyBaseVolume();
        holdWake(totalMs + 120000);
        foreground(Notifications.night(this, textFor(elapsedMs())));
        if (Cfg.minutesCall(this)) initTts();
        Cfg.put(this, "lastIssue", "");
        Cfg.put(this, "lastStartedAt", System.currentTimeMillis());
        h.post(tick);
    }

    private void startPreview(String mixJson) {
        stopAudioOnly();
        preMin = Cfg.preMin(this);
        JSONArray mix;
        try { mix = new JSONArray(mixJson == null ? "[]" : mixJson); }
        catch (Exception e) { mix = Cfg.mix(this); }
        if (mix.length() == 0) mix = Cfg.mix(this);
        long fullMs = preMin * 60000L;
        long previewMs = Math.max(18000L, Math.min(45000L, preMin * 4000L));
        buildSlots(mix, fullMs, (double) previewMs / fullMs);
        totalMs = previewMs;
        useRamp = true;
        mode = MODE_PREVIEW;
        startElapsed = SystemClock.elapsedRealtime();
        foreground(Notifications.night(this, "Listening to your pre-alarm"));
        holdWake(previewMs + 60000);
        h.post(tick);
    }

    private void startRoom(String mixJson) {
        stopAudioOnly();
        preMin = Cfg.preMin(this);
        JSONArray mix;
        try { mix = new JSONArray(mixJson == null ? "[]" : mixJson); }
        catch (Exception e) { mix = Cfg.mix(this); }
        if (mix.length() == 0) mix = Cfg.mix(this);
        long fullMs = preMin * 60000L;
        double[] points = {0.0, 0.5, 0.9};
        slots.clear();
        for (int s = 0; s < points.length; s++) {
            long at = (long) (points[s] * fullMs);
            double ramp = 0.06 + 0.94 * Math.pow(points[s], 1.7);
            for (int i = 0; i < mix.length(); i++) {
                JSONObject o = mix.optJSONObject(i);
                if (o == null) continue;
                long startMs = o.optInt("minute", 0) * 60000L;
                if (startMs > at) continue;
                Slot sl = new Slot();
                sl.id = o.optString("id");
                sl.startMs = s * 15000L;
                sl.endMs = sl.startMs + 15000L;
                sl.level = (int) Math.max(1, Math.min(100, o.optInt("level", 100) * ramp));
                slots.add(sl);
            }
        }
        totalMs = 45000L;
        useRamp = false;
        mode = MODE_ROOM;
        startElapsed = SystemClock.elapsedRealtime();
        foreground(Notifications.night(this, "Checking your room"));
        holdWake(totalMs + 60000);
        h.post(tick);
    }

    private void startSound(String id, int level) {
        stopAudioOnly();
        slots.clear();
        Slot s = new Slot();
        s.id = id;
        s.startMs = 0;
        s.endMs = 25000L;
        s.level = Math.max(5, Math.min(100, level));
        slots.add(s);
        totalMs = 25000L;
        useRamp = false;
        mode = MODE_SOUND;
        startElapsed = SystemClock.elapsedRealtime();
        foreground(Notifications.night(this, Sounds.nameOf(this, id)));
        holdWake(totalMs + 60000);
        h.post(tick);
    }

    private void startSleep(String id, int minutes) {
        stopAudioOnly();
        slots.clear();
        Slot s = new Slot();
        s.id = id;
        s.startMs = 0;
        s.endMs = minutes * 60000L;
        s.level = 100;
        slots.add(s);
        totalMs = minutes * 60000L;
        useRamp = false;
        mode = MODE_SLEEP;
        startElapsed = SystemClock.elapsedRealtime();
        foreground(Notifications.sleep(this, minutes + " min of " + Sounds.nameOf(this, id)));
        holdWake(totalMs + 60000);
        h.post(tick);
    }

    private void buildSlots(JSONArray mix, long fullMs, double scale) {
        slots.clear();
        List<JSONObject> list = new ArrayList<>();
        for (int i = 0; i < mix.length(); i++) {
            JSONObject o = mix.optJSONObject(i);
            if (o != null) list.add(o);
        }
        list.sort((a, b) -> a.optInt("minute", 0) - b.optInt("minute", 0));
        for (int i = 0; i < list.size(); i++) {
            JSONObject o = list.get(i);
            Slot s = new Slot();
            s.id = o.optString("id");
            long startMs = Math.min(fullMs - 1000L, o.optInt("minute", 0) * 60000L);
            long endMs = (i + 1 < list.size())
                    ? Math.min(fullMs, list.get(i + 1).optInt("minute", 0) * 60000L)
                    : fullMs;
            if (endMs <= startMs) endMs = Math.min(fullMs, startMs + 5000L);
            s.startMs = (long) (startMs * scale);
            s.endMs = (long) (endMs * scale);
            s.level = Math.max(5, Math.min(100, o.optInt("level", 100)));
            slots.add(s);
        }
    }

    // ---------- engine ----------

    private long elapsedMs() {
        return SystemClock.elapsedRealtime() - startElapsed;
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (mode == null) return;
            long el = elapsedMs();
            if (el >= totalMs) {
                finishMode();
                return;
            }
            double ramp = useRamp ? (0.06 + 0.94 * Math.pow((double) el / totalMs, 1.7)) : 1.0;
            int active = 0;
            for (Slot s : slots) if (el >= s.startMs && el < s.endMs) active++;
            if (active == 0) active = 1;

            for (Slot s : slots) {
                boolean on = el >= s.startMs && el < s.endMs;
                if (on) {
                    if (s.mp == null) {
                        try {
                            s.mp = player(s.id);
                            s.mp.start();
                        } catch (Exception e) {
                            Log.e(TAG, "player " + s.id, e);
                            issue = "One of the sounds could not be played (" + s.id + ").";
                            continue;
                        }
                    }
                    double fadeIn = Math.min(1.0, (el - s.startMs) / 4000.0);
                    double fadeOut = Math.min(1.0, (s.endMs - el) / 3000.0);
                    double g;
                    if (MODE_SLEEP.equals(mode)) {
                        long in = 60000, out = 60000;
                        g = Math.min(1.0, el / (double) in) * Math.min(1.0, (totalMs - el) / (double) out);
                        if (!Cfg.sleepFade(NightService.this)) g = 1.0;
                    } else if (MODE_SOUND.equals(mode)) {
                        g = fadeIn * fadeOut;
                    } else {
                        g = (s.level / 100.0) * ramp * fadeIn * fadeOut / Math.pow(active, 0.55);
                    }
                    if (g < 0) g = 0;
                    if (g > 1) g = 1;
                    try { s.mp.setVolume((float) g, (float) g); } catch (Exception ignored) { }
                } else if (s.mp != null && el >= s.endMs) {
                    try { s.mp.stop(); } catch (Exception ignored) { }
                    try { s.mp.release(); } catch (Exception ignored) { }
                    s.mp = null;
                }
            }

            if (MODE_NIGHT.equals(mode)) {
                checkUserVolume();
                long remainMs = totalMs - el;
                int remainMin = (int) Math.ceil(remainMs / 60000.0);
                if (remainMin != lastRemaining) {
                    lastRemaining = remainMin;
                    if (remainMin <= Math.min(10, preMin) && remainMin > 0 && Cfg.minutesCall(NightService.this)) {
                        speak(remainMin == 1 ? "One minute until your alarm" : remainMin + " minutes until your alarm");
                    }
                }
                if (SystemClock.elapsedRealtime() - lastNotif > 15000) {
                    lastNotif = SystemClock.elapsedRealtime();
                    updateNightNotification(remainMin);
                }
            }
            h.postDelayed(this, 350);
        }
    };

    private String textFor(long el) {
        int remainMin = (int) Math.ceil(Math.max(0, totalMs - el) / 60000.0);
        if (remainMin <= 0) return "Your alarm is about to ring";
        return remainMin + " min until your alarm";
    }

    private void updateNightNotification(int remainMin) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        String text = remainMin <= 0 ? "Your alarm is about to ring"
                : remainMin + " min until your alarm";
        nm.notify(NOTIF_ID, Notifications.night(this, text));
    }

    private void initTts() {
        if (tts != null) return;
        tts = new TextToSpeech(this, status -> {
            ttsReady = status == TextToSpeech.SUCCESS;
            if (ttsReady) {
                try { tts.setLanguage(Locale.getDefault()); } catch (Exception ignored) { }
                tts.setSpeechRate(0.92f);
            }
        });
    }

    private void speak(String text) {
        if (tts == null) return;
        if (!ttsReady) return;
        try { tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "spa"); } catch (Exception ignored) { }
    }

    // ---------- finish ----------

    private void finishMode() {
        if (finished) return;
        finished = true;
        boolean wasNight = MODE_NIGHT.equals(mode);
        int playedSec = (int) Math.min(totalMs, elapsedMs()) / 1000;
        String usedMode = mode;
        stopAudioOnly();
        restoreVolume();
        if (wl != null && wl.isHeld()) wl.release();
        wl = null;
        mode = null;

        if (wasNight) {
            long startedAt = Cfg.sp(NightService.this).getLong("lastStartedAt", System.currentTimeMillis());
            int alarmMin = Cfg.alarmMin(NightService.this);
            JSONObject e = new JSONObject();
            try {
                e.put("date", today());
                e.put("at", startedAt);
                e.put("alarmMin", alarmMin);
                e.put("preMin", preMin);
                e.put("playedSec", playedSec);
                e.put("mixName", mixName());
                e.put("baseVolume", Cfg.baseVolume(NightService.this));
                e.put("ok", playedSec > 30);
                e.put("issue", issue == null ? "" : issue);
            } catch (Exception ignored) { }
            Cfg.addHistory(NightService.this, e);
            Cfg.setArmed(NightService.this, false);
            Cfg.put(NightService.this, "lastIssue", issue == null ? "" : issue);
            Scheduler.rearmAll(NightService.this);
            WidgetProvider.updateAll(NightService.this);
            Notifications.morningCheckin(NightService.this, playedSec / 60);
        }
        if (MODE_SLEEP.equals(usedMode)) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIF_ID);
        }
        stopForeground(true);
        stopSelf();
    }

    private String mixName() {
        String custom = Cfg.sp(this).getString("mixName", "");
        if (!custom.isEmpty() && "custom".equals(Cfg.presetId(this))) return custom;
        return Sounds.findPreset(Cfg.presetId(this))[1];
    }

    private String today() {
        Calendar c = Calendar.getInstance();
        return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR),
                c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    private void stopAudioOnly() {
        h.removeCallbacks(tick);
        for (Slot s : slots) {
            if (s.mp != null) {
                try { s.mp.stop(); } catch (Exception ignored) { }
                try { s.mp.release(); } catch (Exception ignored) { }
                s.mp = null;
            }
        }
        slots.clear();
    }

    private void stopEverything(boolean userAsked) {
        boolean wasNight = MODE_NIGHT.equals(mode);
        int playedSec = (int) Math.min(totalMs, Math.max(0, elapsedMs())) / 1000;
        String usedMode = mode;
        stopAudioOnly();
        restoreVolume();
        if (wl != null && wl.isHeld()) wl.release();
        wl = null;
        mode = null;
        if (wasNight && playedSec > 20) {
            JSONObject e = new JSONObject();
            try {
                e.put("date", today());
                e.put("at", System.currentTimeMillis());
                e.put("alarmMin", Cfg.alarmMin(this));
                e.put("preMin", preMin);
                e.put("playedSec", playedSec);
                e.put("mixName", mixName());
                e.put("baseVolume", Cfg.baseVolume(this));
                e.put("ok", true);
                e.put("issue", "You stopped it.");
            } catch (Exception ignored) { }
            Cfg.addHistory(this, e);
        }
        if (MODE_NIGHT.equals(usedMode) || MODE_SLEEP.equals(usedMode)) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIF_ID);
        }
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (MODE_NIGHT.equals(mode) && !finished) {
            Cfg.put(this, "lastIssue", "The pre-alarm was cut short. Android stopped the app while it was playing.");
        }
        stopAudioOnly();
        restoreVolume();
        if (wl != null && wl.isHeld()) wl.release();
        if (tts != null) { try { tts.shutdown(); } catch (Exception ignored) { } }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
