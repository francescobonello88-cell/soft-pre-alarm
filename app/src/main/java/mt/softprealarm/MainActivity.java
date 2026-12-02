package mt.softprealarm;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.UUID;

public class MainActivity extends Activity {
    private static final int RC_FILE = 100;
    private static final int RC_NOTIF = 101;
    private WebView web;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Notifications.channels(this);
        Scheduler.rearmAll(this);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.setBackgroundColor(0xFF0B1020);
        web.setWebViewClient(new WebViewClient());
        web.addJavascriptInterface(new Bridge(), "Native");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, RC_NOTIF);
        }
        openRequestedPage(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        openRequestedPage(intent);
    }

    private void openRequestedPage(Intent intent) {
        String page = intent == null ? null : intent.getStringExtra("page");
        if (page == null) return;
        intent.removeExtra("page");
        h.postDelayed(() -> js("window.__openPage && window.__openPage(" + JSONObject.quote(page) + ")"), 700);
    }

    private void js(final String code) {
        h.post(() -> {
            if (web != null) web.evaluateJavascript(code, null);
        });
    }

    private void startSvc(Intent i) {
        i.setClass(this, NightService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
        } catch (Exception ignored) { }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            js("window.__back && window.__back()");
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }

    // ---------- bridge ----------

    class Bridge {

        @JavascriptInterface
        public String state() {
            try { return stateJson().toString(); }
            catch (Exception e) { return "{}"; }
        }

        @JavascriptInterface
        public void save(String json) {
            try {
                JSONObject o = new JSONObject(json);
                JSONArray names = o.names();
                if (names == null) return;
                for (int i = 0; i < names.length(); i++) {
                    String k = names.getString(i);
                    Object v = o.get(k);
                    if (v instanceof JSONArray) Cfg.put(MainActivity.this, k, v.toString());
                    else if (v instanceof Boolean) Cfg.put(MainActivity.this, k, v);
                    else if (v instanceof Integer) Cfg.put(MainActivity.this, k, v);
                    else if (v instanceof Number) Cfg.put(MainActivity.this, k, ((Number) v).intValue());
                    else Cfg.put(MainActivity.this, k, String.valueOf(v));
                }
                Scheduler.rearmAll(MainActivity.this);
                WidgetProvider.updateAll(MainActivity.this);
            } catch (Exception ignored) { }
        }

        @JavascriptInterface
        public void setArmed(boolean v) {
            Cfg.setArmed(MainActivity.this, v);
            Scheduler.armNight(MainActivity.this);
            WidgetProvider.updateAll(MainActivity.this);
            js("window.__native('armed'," + v + ")");
        }

        @JavascriptInterface
        public void preview(String mixJson) {
            startSvc(new Intent().setAction(NightService.A_PREVIEW).putExtra(NightService.EX_MIX, mixJson));
        }

        @JavascriptInterface
        public void previewSound(String id, int level) {
            startSvc(new Intent().setAction(NightService.A_SOUND)
                    .putExtra(NightService.EX_SOUND, id).putExtra(NightService.EX_LEVEL, level));
        }

        @JavascriptInterface
        public void checkRoom() {
            startSvc(new Intent().setAction(NightService.A_ROOM)
                    .putExtra(NightService.EX_MIX, Cfg.mix(MainActivity.this).toString()));
        }

        @JavascriptInterface
        public void sleepAid(String id, int minutes) {
            startSvc(new Intent().setAction(NightService.A_SLEEP)
                    .putExtra(NightService.EX_SOUND, id).putExtra(NightService.EX_MIN, minutes));
        }

        @JavascriptInterface
        public void stopAudio() {
            startSvc(new Intent().setAction(NightService.A_STOP));
        }

        @JavascriptInterface
        public void pickSound() {
            h.post(() -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("audio/*");
                try { startActivityForResult(i, RC_FILE); } catch (Exception ignored) { }
            });
        }

        @JavascriptInterface
        public void deleteSound(String id) {
            JSONArray custom = Cfg.custom(MainActivity.this);
            JSONArray out = new JSONArray();
            for (int i = 0; i < custom.length(); i++) {
                JSONObject o = custom.optJSONObject(i);
                if (o == null) continue;
                if (id.equals(o.optString("id"))) {
                    try { new File(o.optString("path")).delete(); } catch (Exception ignored) { }
                } else {
                    out.put(o);
                }
            }
            Cfg.setCustom(MainActivity.this, out);
            js("window.__native('deleted',{})");
        }

        @JavascriptInterface
        public void saveCheckin(String json) {
            try { Cfg.addCheckin(MainActivity.this, new JSONObject(json)); } catch (Exception ignored) { }
            Cfg.put(MainActivity.this, "lastIssue", "");
        }

        @JavascriptInterface
        public void clearHistory() {
            Cfg.put(MainActivity.this, "history", "[]");
            Cfg.put(MainActivity.this, "checkins", "[]");
            Cfg.put(MainActivity.this, "lastIssue", "");
        }

        @JavascriptInterface
        public void vibrate(int ms) {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null) return;
            try {
                if (Build.VERSION.SDK_INT >= 26)
                    v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
                else v.vibrate(ms);
            } catch (Exception ignored) { }
        }

        @JavascriptInterface
        public void askNotif() {
            h.post(() -> {
                if (Build.VERSION.SDK_INT >= 33)
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, RC_NOTIF);
            });
        }

        @JavascriptInterface
        public void askExact() {
            h.post(() -> {
                if (Build.VERSION.SDK_INT >= 31) {
                    try {
                        startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception ignored) { }
                }
            });
        }

        @JavascriptInterface
        public void askBattery() {
            h.post(() -> {
                try {
                    Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                } catch (Exception e) {
                    try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
                    catch (Exception ignored) { }
                }
            });
        }

        @JavascriptInterface
        public void refreshWidget() {
            WidgetProvider.updateAll(MainActivity.this);
        }

        @JavascriptInterface
        public void tell(String msg) {
            h.post(() -> js("window.__native('toast'," + JSONObject.quote(msg) + ")"));
        }
    }

    private JSONObject stateJson() throws Exception {
        JSONObject o = new JSONObject();
        o.put("alarmMin", Cfg.alarmMin(this));
        o.put("alarmText", Cfg.hhmm(Cfg.alarmMin(this)));
        o.put("preMin", Cfg.preMin(this));
        o.put("armed", Cfg.armed(this));
        o.put("days", Cfg.days(this));
        o.put("baseVolume", Cfg.baseVolume(this));
        o.put("minutesCall", Cfg.minutesCall(this));
        o.put("tapGame", Cfg.tapGame(this));
        o.put("bedtimeOn", Cfg.bedtimeOn(this));
        o.put("bedtimeMin", Cfg.bedtimeMin(this));
        o.put("bedtimeText", Cfg.hhmm(Cfg.bedtimeMin(this)));
        o.put("autoStart", Cfg.autoStart(this));
        o.put("presetId", Cfg.presetId(this));
        o.put("mixName", Cfg.sp(this).getString("mixName", ""));
        o.put("mix", Cfg.mix(this));
        o.put("presets", Sounds.presetsJson());
        o.put("library", Sounds.library(this));
        o.put("sleepSound", Cfg.sleepSound(this));
        o.put("sleepMinutes", Cfg.sleepMinutes(this));
        o.put("sleepFade", Cfg.sleepFade(this));
        o.put("nextText", Scheduler.describeNext(this));
        o.put("nextAt", Scheduler.nextTrigger(this));
        o.put("history", Cfg.history(this));
        o.put("checkins", Cfg.checkins(this));
        o.put("lastIssue", Cfg.sp(this).getString("lastIssue", ""));
        o.put("notifOk", Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED);
        o.put("exactOk", Scheduler.exactAllowed(this));
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        o.put("batteryOk", pm != null && pm.isIgnoringBatteryOptimizations(getPackageName()));
        o.put("version", "1.1");
        return o;
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != RC_FILE || res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            Uri uri = data.getData();
            String name = "My sound";
            try (Cursor cur = getContentResolver().query(uri, null, null, null, null)) {
                if (cur != null && cur.moveToFirst()) {
                    int idx = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) name = cur.getString(idx);
                }
            } catch (Exception ignored) { }
            if (name != null && name.lastIndexOf('.') > 0) name = name.substring(0, name.lastIndexOf('.'));
            String id = "user-" + UUID.randomUUID().toString().substring(0, 8);
            File dir = new File(getFilesDir(), "custom");
            if (!dir.exists()) dir.mkdirs();
            File out = new File(dir, id + ".audio");
            try (InputStream in = getContentResolver().openInputStream(uri);
                 FileOutputStream fos = new FileOutputStream(out)) {
                byte[] buf = new byte[65536];
                int r;
                while (in != null && (r = in.read(buf)) > 0) fos.write(buf, 0, r);
            }
            JSONArray custom = Cfg.custom(this);
            JSONObject entry = new JSONObject();
            entry.put("id", id);
            entry.put("name", name);
            entry.put("path", out.getAbsolutePath());
            custom.put(entry);
            Cfg.setCustom(this, custom);
            js("window.__native('soundAdded'," + JSONObject.quote(entry.toString()) + ")");
        } catch (Exception e) {
            js("window.__native('toast'," + JSONObject.quote("Could not add that file.") + ")");
        }
    }
}
