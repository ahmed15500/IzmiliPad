package com.ahmed.izmilipad;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/** تخزين محلي لإزميلي واتش: جلسات، حلقات، مكافآت معروضة/مسحوبة منفصلين. */
public final class WatchStore {
    private static final String P = "izmiliwatch";
    private WatchStore() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(P, Context.MODE_PRIVATE);
    }

    public static Set<String> selectedApps(Context c) {
        return new HashSet<>(prefs(c).getStringSet("apps", new HashSet<>()));
    }

    public static void setSelectedApps(Context c, Set<String> apps) {
        prefs(c).edit().putStringSet("apps", apps).apply();
    }

    public static String sessionState(Context c) {
        return prefs(c).getString("state", "stopped"); // running|paused|stopped
    }

    public static void setSessionState(Context c, String s) {
        prefs(c).edit().putString("state", s).apply();
    }

    public static long sessionSeconds(Context c) {
        return prefs(c).getLong("session_seconds", 0);
    }

    public static void setSessionSeconds(Context c, long v) {
        prefs(c).edit().putLong("session_seconds", v).apply();
    }

    public static long totalSeconds(Context c) {
        return prefs(c).getLong("total_seconds", 0);
    }

    public static void addTotalSeconds(Context c, long v) {
        prefs(c).edit().putLong("total_seconds", totalSeconds(c) + v).apply();
    }

    public static int completedEpisodes(Context c) {
        return prefs(c).getInt("episodes", 0);
    }

    public static void addEpisode(Context c) {
        prefs(c).edit().putInt("episodes", completedEpisodes(c) + 1).apply();
    }

    public static String currentApp(Context c) {
        return prefs(c).getString("current_app", "—");
    }

    public static void setCurrentApp(Context c, String v) {
        prefs(c).edit().putString("current_app", v).apply();
    }

    public static String currentEpisode(Context c) {
        return prefs(c).getString("current_episode", "—");
    }

    public static void setCurrentEpisode(Context c, String v) {
        prefs(c).edit().putString("current_episode", v).apply();
    }

    public static String statusLine(Context c) {
        return prefs(c).getString("status", "جاهز");
    }

    public static void setStatusLine(Context c, String v) {
        prefs(c).edit().putString("status", v).apply();
    }

    /** مكافآت معروضة داخل التطبيقات (إدخال يدوي) — منفصلة عن المسحوب فعليًا. */
    public static double rewardsDisplayed(Context c) {
        return Double.longBitsToDouble(prefs(c).getLong("rewards_displayed", 0));
    }

    public static void addRewardsDisplayed(Context c, double v) {
        prefs(c).edit().putLong("rewards_displayed",
                Double.doubleToLongBits(rewardsDisplayed(c) + v)).apply();
    }

    /** أرباح اتسحبت بنجاح فعلًا (إدخال يدوي بعد السحب). */
    public static double rewardsWithdrawn(Context c) {
        return Double.longBitsToDouble(prefs(c).getLong("rewards_withdrawn", 0));
    }

    public static void addRewardsWithdrawn(Context c, double v) {
        prefs(c).edit().putLong("rewards_withdrawn",
                Double.doubleToLongBits(rewardsWithdrawn(c) + v)).apply();
    }

    public static boolean autoNext(Context c) {
        return prefs(c).getBoolean("auto_next", false);
    }

    public static void setAutoNext(Context c, boolean v) {
        prefs(c).edit().putBoolean("auto_next", v).apply();
    }

    public static int targetMinutes(Context c) {
        return prefs(c).getInt("target_minutes", 60);
    }

    public static void setTargetMinutes(Context c, int v) {
        prefs(c).edit().putInt("target_minutes", Math.max(5, v)).apply();
    }

    public static long dataBytesSession(Context c) {
        return prefs(c).getLong("data_bytes", 0);
    }

    public static void setDataBytesSession(Context c, long v) {
        prefs(c).edit().putLong("data_bytes", v).apply();
    }
}
