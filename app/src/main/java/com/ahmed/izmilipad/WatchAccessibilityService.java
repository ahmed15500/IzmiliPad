package com.ahmed.izmilipad;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Path;
import android.graphics.Rect;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * خدمة كشف إزميلي واتش (v10) — منفصلة تمامًا عن PadService بتاعة المابّر.
 *
 * بتشتغل بس على التطبيقات اللي المستخدم اختارها بنفسه (allowlist من
 * WatchStore، وMixReels ‏com.Mix.Reels مقترح في المنتقي)، وبتتجاهل أي
 * تطبيق تاني. بتقرأ نصوص الواجهة الظاهرة (عنوان/رقم الحلقة، زر التالي،
 * تحميل، خطأ اتصال، عملات/نقاط معروضة) وبتسجل كل كشف في سجل مرئي.
 *
 * الأتمتة (افتراضيًا مقفولة، المستخدم يشغّلها): ضغط زر «الحلقة التالية»
 * بس لما يظهر سياق نهاية حلقة، بتهدئة 20 ثانية وبحد أقصى 30 ضغطة للجلسة.
 * ممنوع نهائيًا: ضغط إعلانات أو تخطيها، تفاعل وهمي، التفاف على anti-bot
 * أو قواعد المكافآت. لو ظهر مؤشر إعلان: لا ضغط، وتسجيل في السجل.
 *
 * حد صريح: التطبيقات اللي بترسم واجهة الفيديو كـcanvas/surface ممكن ما
 * تعرّضش نصوص كتير لخدمة إمكانية الوصول — وقتها السجل هيقول كده بصراحة.
 */
public class WatchAccessibilityService extends AccessibilityService {
    public static final String MIXREELS_PKG = "com.Mix.Reels";
    private static final long SCAN_THROTTLE_MS = 900;
    private static final long CLICK_COOLDOWN_MS = 20_000;
    private static final int MAX_CLICKS_PER_SESSION = 30;
    private static final long BUFFER_AUTOPAUSE_MS = 30_000;
    private static final long EPISODE_MIN_MS = 15_000;

    private long lastScan = 0;
    private long lastClick = 0;
    private long bufferingSince = 0;
    private boolean wasBuffering = false;
    private long lastResumeClick = 0;
    private long lastSpeedClick = 0;
    private String lastForegroundPkg = "";
    private String lastLoggedKey = "";
    private long lastLogAt = 0;

    // أنماط حلقة: عربي/إنجليزي، أرقام عربية مشرقية كمان
    private static final Pattern EPISODE = Pattern.compile(
            "(?:الحلقة|حلقة|الجزء|جزء|episode|ep\\.?|part|chapter|ch\\.?)\\s*[:#\\-]?\\s*([0-9٠-٩]+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern REWARD = Pattern.compile(
            "([0-9][0-9,\\.]*\\s*(?:عملة|عملات|نقطة|نقاط|coins?|points?|pts|كاش|cash|\\$|جنيه|EGP|USD)"
                    + "|(?:الرصيد|رصيدك|balance|المكافأة|مكافأة|reward|earnings?|أرباح)\\s*[:]?\\s*[0-9][0-9,\\.]*\\s*\\$?)",
            Pattern.CASE_INSENSITIVE);

    private static final String[] NEXT_TEXTS = {
            "الحلقة التالية", "تشغيل التالية", "شاهد التالية", "التالي",
            "next episode", "play next", "watch next", "next ep", "up next"};
    private static final String[] END_CONTEXT = {
            "انتهت الحلقة", "انتهى", "الحلقة التالية خلال", "التالي خلال",
            "تشغيل تلقائي", "episode ended", "finished", "up next",
            "next episode in", "autoplay", "auto-play", "continue watching",
            "أكمل المشاهدة", "تابع المشاهدة"};
    private static final String[] AD_TEXTS = {
            "إعلان", "advertisement", "sponsored", "skip ad", "تخطي الإعلان",
            "سيتم تشغيل الإعلان", "ad will", "your video will begin"};
    private static final String[] BUFFER_TEXTS = {
            "جارٍ التحميل", "جاري التحميل", "يرجى الانتظار", "loading",
            "buffering", "please wait"};
    private static final String[] ERROR_TEXTS = {
            "لا يوجد اتصال", "انقطع الاتصال", "حدث خطأ", "حاول مرة أخرى",
            "no connection", "network error", "connection failed",
            "something went wrong", "retry"};

    public static boolean isEnabled(Context c) {
        try {
            String enabled = Settings.Secure.getString(c.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (enabled == null) return false;
            ComponentName me = new ComponentName(c, WatchAccessibilityService.class);
            String flat = me.flattenToString();
            String shortFlat = me.flattenToShortString();
            for (String part : enabled.split(":")) {
                if (part.equalsIgnoreCase(flat) || part.equalsIgnoreCase(shortFlat))
                    return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    @Override public void onInterrupt() {}

    @Override public void onServiceConnected() {
        WatchStore.log(this, "👁 خدمة الكشف اتفعّلت — هتابع التطبيقات المختارة بس");
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getPackageName() == null) return;
        String pkg = event.getPackageName().toString();
        Set<String> allowed = WatchStore.selectedApps(this);

        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            handleForeground(pkg, allowed);
        }
        if (!allowed.contains(pkg)) return; // بره القائمة: تجاهل كامل

        long now = System.currentTimeMillis();
        if (now - lastScan < SCAN_THROTTLE_MS) return;
        lastScan = now;
        scan(pkg);
    }

    /** التطبيق المختار ساب المقدمة: إيقاف مؤقت تلقائي؛ رجع: استكمال. */
    private void handleForeground(String pkg, Set<String> allowed) {
        if (pkg.equals(lastForegroundPkg)) return;
        lastForegroundPkg = pkg;
        String state = WatchStore.sessionState(this);
        if (allowed.contains(pkg)) {
            String label = appLabel(pkg);
            if (!label.equals(WatchStore.currentApp(this))) {
                WatchStore.setCurrentApp(this, label);
                logThrottled("fg:" + pkg, "📺 التطبيق في المقدمة: " + label);
            }
            if ("paused".equals(state) && WatchStore.autoPaused(this)) {
                WatchStore.setAutoPaused(this, false);
                WatchStore.setSessionState(this, "running");
                WatchStore.setStatusLine(this, "الجلسة استكملت تلقائيًا ▶");
                WatchStore.log(this, "▶ رجع التطبيق للمقدمة — الجلسة استكملت");
            }
        } else if (!pkg.equals(getPackageName())
                && !pkg.startsWith("com.android.systemui")
                && "running".equals(state)) {
            WatchStore.setAutoPaused(this, true);
            WatchStore.setSessionState(this, "paused");
            WatchStore.setStatusLine(this, "إيقاف مؤقت تلقائي — التطبيق مش في المقدمة ⏸");
            WatchStore.log(this, "⏸ التطبيق ساب المقدمة — المؤقّت وقف مؤقتًا");
        }
    }

    private String appLabel(String pkg) {
        try {
            return getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) { return pkg; }
    }

    private static class NodeText {
        String text; AccessibilityNodeInfo node; boolean clickable;
    }

    private void scan(String pkg) {
        AccessibilityNodeInfo root = null;
        try { root = getRootInActiveWindow(); } catch (Exception ignored) {}
        if (root == null) return;
        List<NodeText> texts = new ArrayList<>();
        collect(root, texts, 0);
        try { root.recycle(); } catch (Exception ignored) {}

        StringBuilder all = new StringBuilder();
        for (NodeText t : texts) all.append(t.text).append(" | ");
        String screen = all.toString();
        String lower = screen.toLowerCase(Locale.ROOT);
        boolean sessionRunning = "running".equals(WatchStore.sessionState(this));

        detectEpisode(texts, sessionRunning);
        boolean ad = containsAny(lower, AD_TEXTS);
        boolean buffering = containsAny(lower, BUFFER_TEXTS);
        boolean error = containsAny(lower, ERROR_TEXTS);
        detectPlayback(ad, buffering, error, sessionRunning);
        detectRewards(screen);
        detectNext(texts, lower, ad, sessionRunning);
        handleAutoResume(texts, ad, buffering, sessionRunning);
        handleSpeedRequest(texts, ad, sessionRunning);

        if (texts.isEmpty() || screen.trim().length() < 4) {
            logThrottled("notext:" + pkg,
                    "⚠️ شايف التطبيق بس مفيش نصوص واجهة ظاهرة للكشف (ممكن يكون بيرسم الفيديو كسطح رسومي)");
        }
    }

    private void collect(AccessibilityNodeInfo node, List<NodeText> out, int depth) {
        if (node == null || depth > 24 || out.size() > 400) return;
        CharSequence t = node.getText();
        CharSequence d = node.getContentDescription();
        String text = t != null ? t.toString().trim() : "";
        String desc = d != null ? d.toString().trim() : "";
        String combined = (text + " " + desc).trim();
        if (!combined.isEmpty()) {
            NodeText nt = new NodeText();
            nt.text = combined;
            nt.node = AccessibilityNodeInfo.obtain(node);
            nt.clickable = node.isClickable() || hasClickableAncestor(node);
            out.add(nt);
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                collect(child, out, depth + 1);
                try { child.recycle(); } catch (Exception ignored) {}
            }
        }
    }

    private boolean hasClickableAncestor(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo p = node.getParent();
        int hops = 0;
        while (p != null && hops++ < 4) {
            if (p.isClickable()) return true;
            AccessibilityNodeInfo next = p.getParent();
            try { p.recycle(); } catch (Exception ignored) {}
            p = next;
        }
        return false;
    }

    private void detectEpisode(List<NodeText> texts, boolean sessionRunning) {
        for (NodeText t : texts) {
            Matcher m = EPISODE.matcher(t.text);
            if (!m.find()) continue;
            String num = toWesternDigits(m.group(1));
            String label = "الحلقة " + num;
            String key = label;
            String prev = WatchStore.episodeKey(this);
            if (!key.equals(prev)) {
                long watchedPrev = System.currentTimeMillis()
                        - WatchStore.episodeSince(this);
                WatchStore.setEpisodeKey(this, key);
                WatchStore.setCurrentEpisode(this, label);
                if (prev.isEmpty()) {
                    WatchStore.log(this, "🎬 اتكشفت " + label + " على الشاشة");
                } else if (sessionRunning && watchedPrev >= EPISODE_MIN_MS) {
                    WatchStore.addEpisode(this);
                    WatchStore.log(this, "✔ " + prev + " اكتملت وبدأت " + label
                            + " (اتعدّت تلقائيًا، الإجمالي "
                            + WatchStore.completedEpisodes(this) + ")");
                } else {
                    WatchStore.log(this, "🎬 الحلقة الظاهرة بقت " + label
                            + (sessionRunning ? "" : " (الجلسة مش شغالة، من غير عدّ)"));
                }
            }
            return;
        }
    }

    private void detectPlayback(boolean ad, boolean buffering, boolean error,
                                  boolean sessionRunning) {
        String state;
        if (ad) state = "إعلان شغال 📢";
        else if (error) state = "خطأ اتصال ⚠️";
        else if (buffering) state = "تحميل… ⏳";
        else state = "بيتشغل ▶";
        if (!state.equals(WatchStore.playbackState(this))) {
            WatchStore.setPlaybackState(this, state);
            if (ad) logThrottled("ad", "📢 إعلان ظاهر — مش هلمس حاجة لحد ما يخلص");
            else if (error) WatchStore.log(this, "⚠️ خطأ اتصال ظاهر على الشاشة");
            else if (buffering) logThrottled("buf", "⏳ تحميل/تقطيع ظاهر");
        }
        // تحميل طويل: إيقاف مؤقت للمؤقّت، واستكمال لما يخلص
        if (buffering && sessionRunning) {
            if (bufferingSince == 0) bufferingSince = System.currentTimeMillis();
            if (System.currentTimeMillis() - bufferingSince > BUFFER_AUTOPAUSE_MS) {
                WatchStore.setAutoPaused(this, true);
                WatchStore.setSessionState(this, "paused");
                WatchStore.setStatusLine(this, "إيقاف مؤقت — تحميل طويل ⏸");
                WatchStore.log(this, "⏸ التحميل طوّل عن 30 ثانية — المؤقّت وقف مؤقتًا");
                bufferingSince = 0;
            }
        } else {
            if (!buffering) bufferingSince = 0;
            if (!buffering && !ad && "paused".equals(WatchStore.sessionState(this))
                    && WatchStore.autoPaused(this)
                    && WatchStore.selectedApps(this).contains(lastForegroundPkg)) {
                WatchStore.setAutoPaused(this, false);
                WatchStore.setSessionState(this, "running");
                WatchStore.setStatusLine(this, "الجلسة استكملت بعد التحميل ▶");
                WatchStore.log(this, "▶ التحميل خلص — الجلسة استكملت");
            }
        }
    }

    private void detectRewards(String screen) {
        Matcher m = REWARD.matcher(screen);
        if (!m.find()) return;
        String found = m.group(1).trim();
        if (!found.equals(WatchStore.detectedRewards(this))) {
            WatchStore.setDetectedRewards(this, found);
            WatchStore.log(this, "💰 مكافأة معروضة على الشاشة: " + found
                    + " (معروضة بس — مش محسوبة مسحوبة)");
        }
    }

    private void detectNext(List<NodeText> texts, String lower, boolean ad,
                            boolean sessionRunning) {
        NodeText nextNode = null;
        for (NodeText t : texts) {
            String lt = t.text.toLowerCase(Locale.ROOT);
            for (String n : NEXT_TEXTS) {
                if (lt.contains(n.toLowerCase(Locale.ROOT))) { nextNode = t; break; }
            }
            if (nextNode != null) break;
        }
        boolean endContext = containsAny(lower, END_CONTEXT);
        String btnState = nextNode == null ? "مش ظاهر"
                : "ظاهر: «" + trim(nextNode.text) + "»"
                + (endContext ? " + سياق نهاية حلقة" : "");
        if (!btnState.equals(WatchStore.nextButtonState(this))) {
            WatchStore.setNextButtonState(this, btnState);
            if (nextNode != null)
                logThrottled("nextseen", "⏭ زر التالي " + btnState);
        }
        if (nextNode == null) return;

        if (!WatchStore.autoNext(this)) return;      // الأتمتة مقفولة افتراضيًا
        if (!sessionRunning) return;                  // لازم جلسة شغالة
        if (ad) { logThrottled("adblock", "📢 زر التالي ظاهر بس في إعلان — ممنوع الضغط"); return; }
        if (!endContext) return;                      // مش نهاية حلقة: لا ضغط
        long now = System.currentTimeMillis();
        if (now - lastClick < CLICK_COOLDOWN_MS) return;
        if (WatchStore.automationActions(this) >= MAX_CLICKS_PER_SESSION) {
            logThrottled("maxclicks", "🛑 وصلت لحد الضغطات التلقائية للجلسة ("
                    + MAX_CLICKS_PER_SESSION + ") — وقفت الأتمتة");
            return;
        }
        if (clickNode(nextNode.node)) {
            lastClick = now;
            WatchStore.addAutomationAction(this);
            WatchStore.log(this, "⏭ ضغطت «" + trim(nextNode.text)
                    + "» تلقائيًا (ضغطة " + WatchStore.automationActions(this)
                    + " من " + MAX_CLICKS_PER_SESSION + ")");
        } else {
            WatchStore.log(this, "⚠️ حاولت أضغط زر التالي ومقدرتش");
        }
    }

    /**
     * استكمال تلقائي بعد تقطيع/مقاطعة: لو كان بيحمّل وخلص وظهر زر تشغيل،
     * اضغطه (باختيار المستخدم، مقفول افتراضيًا). لا إعلانات.
     */
    private void handleAutoResume(List<NodeText> texts, boolean ad,
                                  boolean buffering, boolean sessionRunning) {
        if (buffering) { wasBuffering = true; return; }
        if (!wasBuffering) return;
        wasBuffering = false;
        if (!sessionRunning || ad || !WatchStore.autoResume(this)) return;
        long now = System.currentTimeMillis();
        if (now - lastResumeClick < 10_000) return;
        for (NodeText t : texts) {
            String lt = t.text.toLowerCase(Locale.ROOT).trim();
            if (lt.equals("تشغيل") || lt.equals("play") || lt.equals("▶")
                    || lt.contains("اضغط للتشغيل") || lt.contains("tap to play")) {
                if (clickNode(t.node)) {
                    lastResumeClick = now;
                    WatchStore.log(this, "▶ استكملت التشغيل تلقائيًا بعد التقطيع");
                }
                return;
            }
        }
    }

    /**
     * سرعة التشغيل من إعدادات التطبيق نفسه بس: المستخدم يطلب سرعة من
     * الداشبورد، ولو التطبيق عارض خيارها في واجهته نضغطه. مفيش حقن
     * سرعة ولا تخطي محتوى — لو التطبيق ما عندوش الخيار، بنقول كده.
     */
    private void handleSpeedRequest(List<NodeText> texts, boolean ad,
                                    boolean sessionRunning) {
        String want = WatchStore.speedRequest(this);
        if (want.isEmpty() || ad || !sessionRunning) return;
        long now = System.currentTimeMillis();
        if (now - lastSpeedClick < 3_000) return;
        String[] variants = {want + "x", want + "×", want + " x", want};
        for (NodeText t : texts) {
            String lt = t.text.toLowerCase(Locale.ROOT).trim();
            for (String v : variants) {
                if (lt.equals(v) || lt.equals(v + " سرعة")) {
                    if (clickNode(t.node)) {
                        lastSpeedClick = now;
                        WatchStore.setSpeedRequest(this, "");
                        WatchStore.log(this, "⏩ اخترت سرعة " + want
                                + "x من إعدادات التطبيق نفسه");
                    }
                    return;
                }
            }
        }
        // خيار السرعة مش ظاهر: افتح قائمة السرعة لو التطبيق عارضها
        for (NodeText t : texts) {
            String lt = t.text.toLowerCase(Locale.ROOT);
            if ((lt.contains("سرعة التشغيل") || lt.contains("playback speed")
                    || lt.equals("السرعة") || lt.equals("speed")) && t.clickable) {
                if (clickNode(t.node)) {
                    lastSpeedClick = now;
                    WatchStore.log(this, "⏩ فتحت قائمة سرعة التشغيل بتاعة التطبيق");
                }
                return;
            }
        }
        logThrottled("nospeed", "⏩ التطبيق مش عارض خيار سرعة تشغيل في الشاشة دي"
                + " — مش هفرض سرعة من بره");
    }

    private boolean clickNode(AccessibilityNodeInfo node) {
        if (node == null) return false;
        AccessibilityNodeInfo target = node;
        int hops = 0;
        while (target != null && !target.isClickable() && hops++ < 4)
            target = target.getParent();
        if (target != null && target.isClickable()
                && target.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            return true;
        // بديل: لمسة على مركز العنصر
        Rect r = new Rect();
        node.getBoundsInScreen(r);
        if (r.width() <= 0 || r.height() <= 0) return false;
        Path path = new Path();
        path.moveTo(r.centerX(), r.centerY());
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 80))
                .build();
        return dispatchGesture(gesture, null, null);
    }

    private boolean containsAny(String lower, String[] needles) {
        for (String n : needles)
            if (lower.contains(n.toLowerCase(Locale.ROOT))) return true;
        return false;
    }

    private void logThrottled(String key, String msg) {
        long now = System.currentTimeMillis();
        if (key.equals(lastLoggedKey) && now - lastLogAt < 60_000) return;
        lastLoggedKey = key;
        lastLogAt = now;
        WatchStore.log(this, msg);
    }

    private String trim(String s) {
        return s.length() > 40 ? s.substring(0, 40) + "…" : s;
    }

    private String toWesternDigits(String s) {
        StringBuilder sb = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if (ch >= '٠' && ch <= '٩') sb.append((char) ('0' + ch - '٠'));
            else sb.append(ch);
        }
        return sb.toString();
    }
}
