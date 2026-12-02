package mt.softprealarm;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Calendar;

public class Cfg {
    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("spa", Context.MODE_PRIVATE);
    }

    static void put(Context c, String k, Object v) {
        SharedPreferences.Editor e = sp(c).edit();
        if (v instanceof Boolean) e.putBoolean(k, (Boolean) v);
        else if (v instanceof Integer) e.putInt(k, (Integer) v);
        else if (v instanceof Long) e.putLong(k, (Long) v);
        else e.putString(k, String.valueOf(v));
        e.apply();
    }

    public static boolean armed(Context c) { return sp(c).getBoolean("armed", false); }
    public static void setArmed(Context c, boolean v) { put(c, "armed", v); }

    public static int alarmMin(Context c) { return sp(c).getInt("alarmMin", 6 * 60 + 45); }
    public static int preMin(Context c) { return Math.max(1, Math.min(60, sp(c).getInt("preMin", 20))); }
    public static int baseVolume(Context c) { return Math.max(5, Math.min(100, sp(c).getInt("baseVolume", 70))); }
    public static boolean minutesCall(Context c) { return sp(c).getBoolean("minutesCall", false); }
    public static boolean tapGame(Context c) { return sp(c).getBoolean("tapGame", false); }
    public static boolean bedtimeOn(Context c) { return sp(c).getBoolean("bedtimeOn", true); }
    public static int bedtimeMin(Context c) { return sp(c).getInt("bedtimeMin", 22 * 60 + 30); }
    public static boolean autoStart(Context c) { return sp(c).getBoolean("autoStart", true); }
    public static String presetId(Context c) { return sp(c).getString("presetId", "ocean-air"); }
    public static String sleepSound(Context c) { return sp(c).getString("sleepSound", "ocean-air"); }
    public static int sleepMinutes(Context c) { return Math.max(5, Math.min(180, sp(c).getInt("sleepMinutes", 60))); }
    public static boolean sleepFade(Context c) { return sp(c).getBoolean("sleepFade", true); }
    public static String lastCheckin(Context c) { return sp(c).getString("lastCheckin", ""); }

    public static JSONArray days(Context c) {
        try { return new JSONArray(sp(c).getString("days", "[2,3,4,5,6]")); }
        catch (JSONException e) { return new JSONArray(); }
    }

    public static boolean isDaySelected(Context c, int calendarDow) {
        JSONArray a = days(c);
        for (int i = 0; i < a.length(); i++) if (a.optInt(i) == calendarDow) return true;
        return false;
    }

    public static JSONArray mix(Context c) {
        String raw = sp(c).getString("mix", "");
        if (raw != null && raw.length() > 2) {
            try {
                JSONArray a = new JSONArray(raw);
                if (a.length() > 0) return a;
            } catch (JSONException ignored) { }
        }
        return Sounds.presetMix(presetId(c), preMin(c));
    }

    public static void setMix(Context c, JSONArray a) { put(c, "mix", a.toString()); }

    public static JSONArray custom(Context c) {
        try { return new JSONArray(sp(c).getString("custom", "[]")); }
        catch (JSONException e) { return new JSONArray(); }
    }

    public static void setCustom(Context c, JSONArray a) { put(c, "custom", a.toString()); }

    public static String customPath(Context c, String id) {
        JSONArray a = custom(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) return o.optString("path", null);
        }
        return null;
    }

    public static String customName(Context c, String id) {
        JSONArray a = custom(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) return o.optString("name", "My sound");
        }
        return null;
    }

    public static JSONArray history(Context c) {
        try { return new JSONArray(sp(c).getString("history", "[]")); }
        catch (JSONException e) { return new JSONArray(); }
    }

    public static void addHistory(Context c, JSONObject entry) {
        JSONArray old = history(c);
        JSONArray out = new JSONArray();
        out.put(entry);
        for (int i = 0; i < old.length() && i < 60; i++) out.put(old.opt(i));
        put(c, "history", out.toString());
    }

    public static JSONArray checkins(Context c) {
        try { return new JSONArray(sp(c).getString("checkins", "[]")); }
        catch (JSONException e) { return new JSONArray(); }
    }

    public static void addCheckin(Context c, JSONObject entry) {
        JSONArray old = checkins(c);
        JSONArray out = new JSONArray();
        out.put(entry);
        for (int i = 0; i < old.length() && i < 60; i++) out.put(old.opt(i));
        put(c, "checkins", out.toString());
        put(c, "lastCheckin", entry.toString());
    }

    public static String hhmm(int min) {
        return String.format(java.util.Locale.US, "%02d:%02d", min / 60, min % 60);
    }
}
