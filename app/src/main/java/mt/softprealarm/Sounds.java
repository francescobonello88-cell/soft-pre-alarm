package mt.softprealarm;

import org.json.JSONArray;
import org.json.JSONObject;

public class Sounds {

    /** id, name, category, blurb */
    public static final String[][] LIB = {
        {"ocean-air", "Ocean Air", "quiet", "Slow, wide ocean breathing. The one on the list."},
        {"soft-rain", "Soft Rain", "quiet", "Steady rain on a window, far away."},
        {"night-air", "Night Air", "quiet", "Low room tone with a few crickets."},
        {"distant-water", "Distant Water", "quiet", "Water heard from another room."},
        {"wind-trees", "Wind in Trees", "quiet", "Wind moving through leaves."},
        {"river", "River", "medium", "A river close by, moving steadily."},
        {"fire", "Fire", "medium", "Crackling wood, warm and dry."},
        {"birds-dawn", "Birds at Dawn", "medium", "Sparse birdsong, no music."},
        {"forest-morning", "Forest Morning", "medium", "Birds, leaves and open air."},
        {"bamboo", "Bamboo", "medium", "Hollow wooden knocks, spaced out."},
        {"wind-chimes", "Wind Chimes", "medium", "Soft chimes in a light wind."},
        {"waterfall", "Waterfall", "louder", "Full, bright water."},
        {"birds-river", "Birds & River", "louder", "River with birds over it."},
        {"morning-light", "Morning Light", "louder", "A warm low pad, like sunrise."},
        {"stream", "Stream", "louder", "Fast, bubbling water."},
        {"gentle-bell", "Gentle Bell", "louder", "A soft bell every few seconds."}
    };

    /** id, name, description, sounds as id:positionFraction:level */
    public static final String[][] PRESETS = {
        {"ocean-air", "Ocean Air", "One sound, nothing else. The default.", "ocean-air:0:100"},
        {"soft-rain-only", "Soft Rain Only", "Rain from the first second to the last.", "soft-rain:0:100"},
        {"river-birds", "River & Birds", "Water, then birds join, then a full river.", "distant-water:0:55,birds-dawn:0.35:70,river:0.7:100"},
        {"fire-rain", "Fire & Rain", "Rain, then a fire starts to crackle.", "soft-rain:0:80,fire:0.45:100"},
        {"birds-dawn", "Birds at Dawn", "Night air, then birdsong, then a whole forest.", "night-air:0:60,birds-dawn:0.3:85,forest-morning:0.62:100"},
        {"meditation-morning", "Meditation Morning", "Bamboo, then a warm pad underneath.", "bamboo:0:80,morning-light:0.4:95"},
        {"clarity", "Clarity Universal", "Ocean air with chimes arriving later.", "ocean-air:0:85,wind-chimes:0.5:100"},
        {"bamboo-morning", "Bamboo Morning", "Bamboo and wind, nothing bright.", "bamboo:0:90,wind-trees:0.5:90"},
        {"deep-forest", "Deep Forest", "Wind, forest, then a stream.", "wind-trees:0:70,forest-morning:0.35:90,stream:0.68:100"},
        {"waterfall-rise", "Waterfall Rise", "Water builds from distant to full.", "distant-water:0:70,river:0.4:85,waterfall:0.75:100"},
        {"gentle-bells", "Gentle Bells", "Night air with soft bells.", "night-air:0:60,gentle-bell:0.5:95"},
        {"morning-light", "Morning Light", "Ocean, warm pad, then birds.", "ocean-air:0:70,morning-light:0.35:90,birds-dawn:0.7:100"}
    };

    public static String[] find(String id) {
        for (String[] s : LIB) if (s[0].equals(id)) return s;
        return null;
    }

    public static String[] findPreset(String id) {
        for (String[] p : PRESETS) if (p[0].equals(id)) return p;
        return PRESETS[0];
    }

    public static JSONArray presetMix(String presetId, int preMin) {
        String[] p = findPreset(presetId);
        JSONArray out = new JSONArray();
        try {
            String[] parts = p[3].split(",");
            int span = Math.max(1, preMin - 1);
            for (String part : parts) {
                String[] f = part.split(":");
                JSONObject o = new JSONObject();
                o.put("id", f[0]);
                o.put("minute", (int) Math.round(Double.parseDouble(f[1]) * span));
                o.put("level", Integer.parseInt(f[2]));
                out.put(o);
            }
        } catch (Exception ignored) { }
        return out;
    }

    /** Full library for the UI: bundled sounds plus the user's own files. */
    public static JSONArray library(android.content.Context c) {
        JSONArray out = new JSONArray();
        try {
            for (String[] s : LIB) {
                JSONObject o = new JSONObject();
                o.put("id", s[0]);
                o.put("name", s[1]);
                o.put("category", s[2]);
                o.put("blurb", s[3]);
                out.put(o);
            }
            JSONArray custom = Cfg.custom(c);
            for (int i = 0; i < custom.length(); i++) {
                JSONObject src = custom.optJSONObject(i);
                if (src == null) continue;
                JSONObject o = new JSONObject();
                o.put("id", src.optString("id"));
                o.put("name", src.optString("name"));
                o.put("category", "your");
                o.put("blurb", "Your own file");
                out.put(o);
            }
        } catch (Exception ignored) { }
        return out;
    }

    public static String nameOf(android.content.Context c, String id) {
        String[] s = find(id);
        if (s != null) return s[1];
        String cn = Cfg.customName(c, id);
        return cn != null ? cn : "Sound";
    }

    public static JSONArray presetsJson() {
        JSONArray out = new JSONArray();
        try {
            for (String[] p : PRESETS) {
                JSONObject o = new JSONObject();
                o.put("id", p[0]);
                o.put("name", p[1]);
                o.put("desc", p[2]);
                JSONArray mix = new JSONArray();
                for (String part : p[3].split(",")) {
                    String[] f = part.split(":");
                    JSONObject m = new JSONObject();
                    m.put("id", f[0]);
                    m.put("frac", Double.parseDouble(f[1]));
                    m.put("level", Integer.parseInt(f[2]));
                    mix.put(m);
                }
                o.put("mix", mix);
                out.put(o);
            }
        } catch (Exception ignored) { }
        return out;
    }
}
