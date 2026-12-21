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

    // ===== الكشف التلقائي (v10) =====

    /** سجل أحداث مرئي للمستخدم — أحدث حدث فوق، بحد أقصى 80 سطر. */
    public static synchronized void log(Context c, String msg) {
        String time = new java.text.SimpleDateFormat("HH:mm:ss",
                java.util.Locale.ROOT).format(new java.util.Date());
        String line = time + "  " + msg;
        String old = prefs(c).getString("event_log", "");
        String joined = old.isEmpty() ? line : line + "\n" + old;
        String[] lines = joined.split("\n");
        if (lines.length > 80) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 80; i++) {
                if (i > 0) sb.append('\n');
                sb.append(lines[i]);
            }
            joined = sb.toString();
        }
        prefs(c).edit().putString("event_log", joined)
                .putString("last_event", msg)
                .putLong("last_event_time", System.currentTimeMillis())
                .apply();
    }

    public static String eventLog(Context c) {
        return prefs(c).getString("event_log", "");
    }

    public static void clearLog(Context c) {
        prefs(c).edit().remove("event_log").remove("last_event")
                .remove("last_event_time").apply();
    }

    public static String lastEvent(Context c) {
        return prefs(c).getString("last_event", "لسه مفيش كشف — فعّل خدمة الكشف وافتح تطبيق مختار");
    }

    public static long lastEventTime(Context c) {
        return prefs(c).getLong("last_event_time", 0);
    }

    /** حالة التشغيل المكتشفة: بيتشغل/تحميل/خطأ اتصال/إعلان/— */
    public static String playbackState(Context c) {
        return prefs(c).getString("playback_state", "—");
    }

    public static void setPlaybackState(Context c, String v) {
        prefs(c).edit().putString("playback_state", v).apply();
    }

    public static String nextButtonState(Context c) {
        return prefs(c).getString("next_btn", "مش ظاهر");
    }

    public static void setNextButtonState(Context c, String v) {
        prefs(c).edit().putString("next_btn", v).apply();
    }

    /** نص مكافآت/نقاط ظهر على الشاشة (عرض فقط، لا يضاف للسجل تلقائيًا). */
    public static String detectedRewards(Context c) {
        return prefs(c).getString("detected_rewards", "—");
    }

    public static void setDetectedRewards(Context c, String v) {
        prefs(c).edit().putString("detected_rewards", v).apply();
    }

    public static int automationActions(Context c) {
        return prefs(c).getInt("auto_actions", 0);
    }

    public static void addAutomationAction(Context c) {
        prefs(c).edit().putInt("auto_actions", automationActions(c) + 1).apply();
    }

    public static void resetAutomationActions(Context c) {
        prefs(c).edit().putInt("auto_actions", 0).apply();
    }

    /** إيقاف مؤقت تلقائي (التطبيق ساب المقدمة/تحميل طويل) — يستكمل وحده عند الرجوع. */
    public static boolean autoPaused(Context c) {
        return prefs(c).getBoolean("auto_paused", false);
    }

    public static void setAutoPaused(Context c, boolean v) {
        prefs(c).edit().putBoolean("auto_paused", v).apply();
    }

    public static String episodeKey(Context c) {
        return prefs(c).getString("episode_key", "");
    }

    public static void setEpisodeKey(Context c, String v) {
        prefs(c).edit().putString("episode_key", v)
                .putLong("episode_since", System.currentTimeMillis()).apply();
    }

    public static long episodeSince(Context c) {
        return prefs(c).getLong("episode_since", 0);
    }

    public static boolean autoResume(Context c) {
        return prefs(c).getBoolean("auto_resume", false);
    }

    public static void setAutoResume(Context c, boolean v) {
        prefs(c).edit().putBoolean("auto_resume", v).apply();
    }

    /** سرعة مطلوبة من إعدادات التطبيق نفسه (مثال "1.5") — فاضية = لا طلب. */
    public static String speedRequest(Context c) {
        return prefs(c).getString("speed_request", "");
    }

    public static void setSpeedRequest(Context c, String v) {
        prefs(c).edit().putString("speed_request", v).apply();
    }

    public static boolean consentShown(Context c) {
        return prefs(c).getBoolean("watch_consent", false);
    }

    public static void setConsentShown(Context c) {
        prefs(c).edit().putBoolean("watch_consent", true).apply();
    }
}
