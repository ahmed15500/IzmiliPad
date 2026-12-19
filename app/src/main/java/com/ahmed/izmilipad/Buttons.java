package com.ahmed.izmilipad;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * تعريف الأزرار، البروفايلات، إعدادات كل زر (نوع الفعل/الفليك/التيربو)،
 * والإعدادات العامة. كل التخزين SharedPreferences محلي — لا شبكة إطلاقًا.
 * الإحداثيات نسبية 0-1 من الشاشة (تعمل في الوضع الأفقي).
 */
public final class Buttons {
    public static final String STICK = "stick";
    public static final String PASS = "pass";       // X
    public static final String THROUGH = "through"; // △
    public static final String SHOOT = "shoot";     // □
    public static final String CROSS = "cross";     // ○
    public static final String DASH = "dash";       // R2
    public static final String SWITCH = "switch";   // L1
    public static final String MATCHUP = "matchup"; // R1
    public static final String L2 = "l2";           // L2 (افتراضيًا skill aiming)
    public static final String PAUSE = "pause";     // Options

    // أنواع فعل الزر
    public static final int ACT_HOLD = 0;   // لمسة مستمرة أثناء الضغط
    public static final int ACT_TAP = 1;    // لمسة قصيرة
    public static final int ACT_FLICK = 2;  // فليك باتجاه ومسافة
    public static final int ACT_TURBO = 3;  // تكرار لمسات أثناء الضغط
    public static final int ACT_TOGGLE = 4; // ضغطة تشغّل لمسة مستمرة وضغطة توقفها
    public static final int ACT_AIM = 5;    // تثبيت لمسة والعصاية اليمين تحركها
    public static final int ACT_MACRO = 6;  // خطوتان: فليك ثم لمسة (مثل تمريرة قوية)
    public static final String[] ACT_NAMES = {
            "ضغط مطوّل", "لمسة", "فليك", "تيربو", "تبديل", "تصويب بالعصاية", "ماكرو خطوتين"};

    // اتجاهات الفليك
    public static final int DIR_UP = 0, DIR_DOWN = 1, DIR_LEFT = 2, DIR_RIGHT = 3;
    public static final String[] DIR_NAMES = {"لفوق", "لتحت", "لشمال", "ليمين"};

    public static final String[][] ALL = {
        {STICK,   "العصاية",   "0.14", "0.68"},
        {PASS,    "X تمرير",   "0.82", "0.80"},
        {THROUGH, "△ بينية",   "0.82", "0.58"},
        {SHOOT,   "□ شوط",     "0.93", "0.58"},
        {CROSS,   "○ عرضية",   "0.82", "0.80"},
        {DASH,    "R2 داش",    "0.93", "0.82"},
        {SWITCH,  "L1 تبديل",  "0.82", "0.80"},
        {MATCHUP, "R1 ضغط",    "0.82", "0.58"},
        {L2,      "L2 تصويب",  "0.93", "0.58"},
        {PAUSE,   "Options",   "0.50", "0.08"},
    };

    private Buttons() {}

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("izmilipad", Context.MODE_PRIVATE);
    }

    // ---------- البروفايلات ----------
    public static List<String> profiles(Context c) {
        List<String> out = new ArrayList<>();
        String s = prefs(c).getString("profiles", "الأساسي");
        for (String p : s.split("\n")) if (!p.trim().isEmpty()) out.add(p.trim());
        if (out.isEmpty()) out.add("الأساسي");
        return out;
    }

    public static String activeProfile(Context c) {
        String a = prefs(c).getString("active_profile", "الأساسي");
        return profiles(c).contains(a) ? a : profiles(c).get(0);
    }

    public static void setActiveProfile(Context c, String name) {
        prefs(c).edit().putString("active_profile", name).apply();
    }

    public static boolean addProfile(Context c, String name) {
        name = name.trim();
        if (name.isEmpty() || profiles(c).contains(name)) return false;
        List<String> ps = profiles(c);
        ps.add(name);
        prefs(c).edit().putString("profiles", String.join("\n", ps))
                .putString("active_profile", name).apply();
        return true;
    }

    public static boolean deleteProfile(Context c, String name) {
        List<String> ps = profiles(c);
        if (ps.size() <= 1 || !ps.remove(name)) return false;
        SharedPreferences.Editor e = prefs(c).edit();
        e.putString("profiles", String.join("\n", ps));
        if (activeProfile(c).equals(name)) e.putString("active_profile", ps.get(0));
        for (String k : prefs(c).getAll().keySet())
            if (k.startsWith("p:" + name + ":")) e.remove(k);
        e.apply();
        return true;
    }

    /** مفتاح داخل البروفايل النشط. */
    private static String pk(Context c, String key) {
        return "p:" + activeProfile(c) + ":" + key;
    }

    // ---------- أماكن الأزرار ----------
    private static float def(String id, int idx) {
        for (String[] b : ALL) if (b[0].equals(id)) return Float.parseFloat(b[idx]);
        return 0.5f;
    }

    public static float x(Context c, String id) {
        // توافق مع v1: مفاتيح قديمة بدون بروفايل تُقرأ كاحتياطي
        return prefs(c).getFloat(pk(c, id + "_x"),
                prefs(c).getFloat(id + "_x", def(id, 2)));
    }

    public static float y(Context c, String id) {
        return prefs(c).getFloat(pk(c, id + "_y"),
                prefs(c).getFloat(id + "_y", def(id, 3)));
    }

    public static void save(Context c, String id, float x, float y) {
        prefs(c).edit().putFloat(pk(c, id + "_x"), clamp(x))
                .putFloat(pk(c, id + "_y"), clamp(y)).apply();
    }

    public static void reset(Context c) {
        SharedPreferences.Editor e = prefs(c).edit();
        for (String[] b : ALL) {
            e.remove(pk(c, b[0] + "_x")); e.remove(pk(c, b[0] + "_y"));
            e.remove(pk(c, b[0] + "_act")); e.remove(pk(c, b[0] + "_dir"));
            e.remove(pk(c, b[0] + "_dist")); e.remove(pk(c, b[0] + "_turbo"));
        }
        e.apply();
    }

    // ---------- إعدادات كل زر ----------
    public static int action(Context c, String id) {
        int d = CROSS.equals(id) ? ACT_FLICK : (L2.equals(id) ? ACT_AIM : ACT_HOLD);
        return prefs(c).getInt(pk(c, id + "_act"), d);
    }

    public static void setAction(Context c, String id, int v) {
        prefs(c).edit().putInt(pk(c, id + "_act"), v).apply();
    }

    public static int flickDir(Context c, String id) {
        return prefs(c).getInt(pk(c, id + "_dir"), DIR_UP);
    }

    public static void setFlickDir(Context c, String id, int v) {
        prefs(c).edit().putInt(pk(c, id + "_dir"), v).apply();
    }

    public static float flickDist(Context c, String id) {
        return prefs(c).getFloat(pk(c, id + "_dist"), 0.18f);
    }

    public static void setFlickDist(Context c, String id, float v) {
        prefs(c).edit().putFloat(pk(c, id + "_dist"),
                Math.max(0.05f, Math.min(0.40f, v))).apply();
    }

    public static int turboMs(Context c, String id) {
        return prefs(c).getInt(pk(c, id + "_turbo"), 140);
    }

    public static void setTurboMs(Context c, String id, int v) {
        prefs(c).edit().putInt(pk(c, id + "_turbo"),
                Math.max(50, Math.min(600, v))).apply();
    }

    // ---------- إعدادات عامة ----------
    public static boolean mappingEnabled(Context c) {
        return prefs(c).getBoolean("enabled", true);
    }

    public static void setMappingEnabled(Context c, boolean v) {
        prefs(c).edit().putBoolean("enabled", v).apply();
    }

    public static float sensitivity(Context c) { // 0.5 - 2.0
        return prefs(c).getFloat("sensitivity", 1.0f);
    }

    public static void setSensitivity(Context c, float v) {
        prefs(c).edit().putFloat("sensitivity", Math.max(0.3f, Math.min(2.5f, v))).apply();
    }

    public static float deadzone(Context c) { // 0.05 - 0.40
        return prefs(c).getFloat("deadzone", 0.18f);
    }

    public static void setDeadzone(Context c, float v) {
        prefs(c).edit().putFloat("deadzone", Math.max(0.03f, Math.min(0.45f, v))).apply();
    }

    public static int hintAlpha(Context c) { return prefs(c).getInt("hint_alpha", 90); }
    public static void setHintAlpha(Context c, int v) {
        prefs(c).edit().putInt("hint_alpha", Math.max(20, Math.min(220, v))).apply();
    }

    public static float hintSize(Context c) { return prefs(c).getFloat("hint_size", 1.0f); }
    public static void setHintSize(Context c, float v) {
        prefs(c).edit().putFloat("hint_size", Math.max(0.5f, Math.min(1.8f, v))).apply();
    }

    public static boolean vibrate(Context c) { return prefs(c).getBoolean("vibrate", false); }
    public static void setVibrate(Context c, boolean v) {
        prefs(c).edit().putBoolean("vibrate", v).apply();
    }

    /** عصاية المؤشر: true = اليمين، false = الشمال. */
    public static boolean cursorRightStick(Context c) {
        return prefs(c).getBoolean("cursor_right", true);
    }

    public static void setCursorRightStick(Context c, boolean v) {
        prefs(c).edit().putBoolean("cursor_right", v).apply();
    }

    public static boolean hintsOn(Context c) { return prefs(c).getBoolean("hints", true); }
    public static void setHintsOn(Context c, boolean v) {
        prefs(c).edit().putBoolean("hints", v).apply();
    }

    // ---------- تصدير/استيراد البروفايل JSON ----------
    public static String exportProfile(Context c) {
        try {
            JSONObject root = new JSONObject();
            root.put("app", "IzmiliPad");
            root.put("profile", activeProfile(c));
            JSONArray arr = new JSONArray();
            for (String[] b : ALL) {
                JSONObject o = new JSONObject();
                o.put("id", b[0]);
                o.put("x", x(c, b[0])); o.put("y", y(c, b[0]));
                o.put("act", action(c, b[0])); o.put("dir", flickDir(c, b[0]));
                o.put("dist", flickDist(c, b[0])); o.put("turbo", turboMs(c, b[0]));
                arr.put(o);
            }
            root.put("buttons", arr);
            return root.toString(1);
        } catch (Exception e) {
            return "";
        }
    }

    /** يستورد في البروفايل النشط. يرجع true عند النجاح. */
    public static boolean importProfile(Context c, String json) {
        try {
            JSONObject root = new JSONObject(json.trim());
            JSONArray arr = root.getJSONArray("buttons");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String id = o.getString("id");
                boolean known = false;
                for (String[] b : ALL) if (b[0].equals(id)) known = true;
                if (!known) continue;
                save(c, id, (float) o.getDouble("x"), (float) o.getDouble("y"));
                setAction(c, id, o.optInt("act", ACT_HOLD));
                setFlickDir(c, id, o.optInt("dir", DIR_UP));
                setFlickDist(c, id, (float) o.optDouble("dist", 0.18));
                setTurboMs(c, id, o.optInt("turbo", 140));
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static float clamp(float v) { return Math.max(0.02f, Math.min(0.98f, v)); }
}
