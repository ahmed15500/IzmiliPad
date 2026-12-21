package com.ahmed.izmilipad;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * إزميلي واتش 👁 — مساعد جلسات مشاهدة داخل IzmiliPad.
 * داشبورد: التطبيق الحالي، الحلقة، وقت المشاهدة، الحلقات المكتملة،
 * مكافآت معروضة مقابل مسحوبة فعليًا (منفصلين)، وحالة الجلسة.
 * بلا تخطي إعلانات، بلا تفاعل وهمي، بلا التفاف على anti-bot —
 * التشغيل التلقائي للحلقة التالية بزر ميديا قياسي فقط وحيث يسمح التطبيق.
 * v10: كشف تلقائي حقيقي عبر WatchAccessibilityService (منفصلة عن
 * مابّر eFootball) للنصوص الظاهرة في التطبيقات المختارة فقط، مع سجل
 * أحداث مرئي. حد صريح: واجهات canvas/surface قد لا تعرّض نصوصًا.
 */
public class WatchActivity extends Activity {
    private static final int BG = Color.parseColor("#0A1038");
    private static final int CARD = Color.parseColor("#1B2566");
    private static final int CARD2 = Color.parseColor("#2A1E4D");
    private static final int TEAL = Color.parseColor("#0FB5A6");
    private static final int TEAL_B = Color.parseColor("#1AD6C4");
    private static final int PURPLE = Color.parseColor("#8E6BFF");
    private static final int ORANGE = Color.parseColor("#FF8A3D");
    private static final int MUTED = Color.parseColor("#C7CDF5");
    private static final int RED = Color.parseColor("#FF6B6B");

    private LinearLayout dashBox;
    private TextView detectStatus;
    private TextView logBox;
    private final android.os.Handler handler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean loop = false;

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{BG, Color.parseColor("#101952"),
                        Color.parseColor("#241447")});
        scroll.setBackground(bg);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(20), dp(18), dp(32));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        scroll.addView(root);

        EyeLogoView logo = new EyeLogoView(this);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(170), dp(120));
        logoLp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(logo, logoLp);

        TextView title = text("إزميلي واتش 👁", 30, Color.WHITE, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title);
        TextView sub = text("IzmiliWatch — جلسات مشاهدة ذكية، باحترام شروط كل تطبيق",
                15, TEAL_B, false);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub);

        // الداشبورد
        LinearLayout dash = card(CARD);
        dash.addView(text("📊 الداشبورد", 19, Color.WHITE, true));
        dashBox = new LinearLayout(this);
        dashBox.setOrientation(LinearLayout.VERTICAL);
        dash.addView(dashBox);
        root.addView(dash, cardLp());

        // التحكم في الجلسة
        LinearLayout ctl = card(CARD2);
        ctl.addView(text("🎬 الجلسة", 19, Color.WHITE, true));
        ctl.addView(primary("▶ بدء جلسة", v -> startWatch(WatchService.ACT_START)), lp());
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button pause = button("⏸ إيقاف مؤقت", v -> startWatch(WatchService.ACT_PAUSE));
        Button resume = button("▶ استكمال", v -> startWatch(WatchService.ACT_RESUME));
        row.addView(pause, halfLp());
        row.addView(resume, halfLp());
        ctl.addView(row);
        Button stop = button("⏹ إيقاف الجلسة", v -> startWatch(WatchService.ACT_STOP));
        stop.setTextColor(RED);
        ctl.addView(stop, lp());
        ctl.addView(button("✔ الحلقة خلصت", v -> episodeDone()), lp());
        LinearLayout ctlRow = new LinearLayout(this);
        ctlRow.setOrientation(LinearLayout.HORIZONTAL);
        ctlRow.addView(button("▶ تشغيل", v -> mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY, "تشغيل")), halfLp());
        ctlRow.addView(button("⏸ إيقاف", v -> mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE, "إيقاف مؤقت")), halfLp());
        ctlRow.addView(button("⏭ التالي", v -> mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT, "الحلقة التالية")), halfLp());
        ctl.addView(ctlRow);
        Switch autoResume = styledSwitch("▶ استكمال تلقائي بعد التقطيع/المقاطعة (مقفول افتراضيًا)");
        autoResume.setChecked(WatchStore.autoResume(this));
        autoResume.setOnCheckedChangeListener((v, c) -> {
            WatchStore.setAutoResume(this, c);
            WatchStore.log(this, c ? "▶ شغّلت الاستكمال التلقائي بعد التقطيع"
                    : "⏸ قفلت الاستكمال التلقائي");
        });
        ctl.addView(autoResume, lp());
        ctl.addView(text("⏩ سرعة التشغيل (من إعدادات التطبيق نفسه لو متاحة):",
                15, MUTED, false));
        LinearLayout speedRow = new LinearLayout(this);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        for (String sp : new String[]{"1", "1.25", "1.5", "2"}) {
            speedRow.addView(button(sp + "x", v -> requestSpeed(sp)), halfLp());
        }
        ctl.addView(speedRow);
        ctl.addView(text("الحد بصراحة: التحكم هنا تشغيل/إيقاف/التالي واستكمال بعد "
                + "التقطيع، والسرعة بس لو MixReels نفسه عارضها في إعداداته. "
                + "مفيش تسريع مفروض من بره، ولا تخطي حلقات ما اتشافتش، ولا "
                + "تخطي إعلانات، ولا محاكاة مشاهدة — دي حاجات بتكسر شروط "
                + "التطبيق وممكن تضيّع حسابك ومكافآتك بدل ما تزودها.",
                14, MUTED, false));
        Switch autoNext = styledSwitch("⏭ تشغيل الحلقة التالية تلقائيًا عند نهاية الحلقة (مقفول افتراضيًا)");
        autoNext.setChecked(WatchStore.autoNext(this));
        autoNext.setOnCheckedChangeListener((v, c) -> {
            WatchStore.setAutoNext(this, c);
            WatchStore.log(this, c ? "⏭ شغّلت التشغيل التلقائي للحلقة التالية"
                    : "⏸ قفلت التشغيل التلقائي");
            refreshDash();
        });
        ctl.addView(autoNext, lp());
        ctl.addView(button("⏱ هدف الجلسة بالدقائق: " + WatchStore.targetMinutes(this),
                v -> editTarget((Button) v)), lp());
        root.addView(ctl, cardLp());

        // الكشف التلقائي
        LinearLayout det = card(CARD);
        det.addView(text("👁 الكشف التلقائي", 19, Color.WHITE, true));
        detectStatus = text("", 16, TEAL_B, true);
        det.addView(detectStatus);
        det.addView(text("خدمة الكشف بتقرأ نصوص الواجهة الظاهرة بس في التطبيقات "
                + "اللي اخترتها (زي MixReels): رقم الحلقة، زر التالي، التحميل، "
                + "خطأ الاتصال، والعملات المعروضة. مش بتقرأ أي تطبيق تاني، "
                + "ومفيش بيانات بتطلع بره تليفونك. التشغيل التلقائي للحلقة "
                + "التالية مقفول افتراضيًا وانت اللي تشغّله من مفتاح الجلسة فوق، "
                + "وبيضغط بس عند نهاية حلقة، وممنوع يلمس إعلان.",
                15, MUTED, false));
        det.addView(primary("تفعيل خدمة الكشف", v -> enableDetection()), lp());
        root.addView(det, cardLp());

        // التطبيقات
        LinearLayout apps = card(CARD);
        apps.addView(text("📺 تطبيقات المشاهدة", 19, Color.WHITE, true));
        TextView appsInfo = text("اختار تطبيقات الفيديو/الترفيه اللي هتتابعها "
                + "(منها MixReels لو مثبت). كشف التطبيق الحالي بيشتغل بس "
                + "للمختارة وبموافقتك من إعدادات Usage Access.",
                15, MUTED, false);
        apps.addView(appsInfo);
        apps.addView(primary("اختيار التطبيقات", v -> pickApps()), lp());
        apps.addView(button("فتح تطبيق مختار", v -> openSelectedApp()), lp());
        apps.addView(button("منح صلاحية Usage Access (كشف التطبيق الحالي)",
                v -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))), lp());
        root.addView(apps, cardLp());

        // المكافآت
        LinearLayout rew = card(CARD2);
        rew.addView(text("💰 المكافآت والأرباح", 19, Color.WHITE, true));
        TextView rewInfo = text("المعروض جوه التطبيقات حاجة، واللي اتسحب فعليًا حاجة تانية — "
                + "سجل كل واحد لوحده بعد ما يتحقق فعلًا. "
                + "مفيش تفاعل وهمي ولا التفاف على شروط أي تطبيق.",
                15, MUTED, false);
        rew.addView(rewInfo);
        rew.addView(button("➕ تسجيل مكافأة معروضة", v -> addMoney(true)), lp());
        rew.addView(button("➕ تسجيل مبلغ اتسحب فعليًا", v -> addMoney(false)), lp());
        root.addView(rew, cardLp());

        // سجل الأحداث
        LinearLayout logCard = card(CARD);
        logCard.addView(text("🧾 سجل الكشف والأحداث", 19, Color.WHITE, true));
        logBox = text("", 14, MUTED, false);
        logCard.addView(logBox);
        logCard.addView(button("مسح السجل", v -> {
            WatchStore.clearLog(this); refreshDash();
        }), lp());
        root.addView(logCard, cardLp());

        TextView note = text("ملحوظة صريحة: الكشف بيقرأ نصوص الواجهة اللي التطبيق "
                + "بيعرضها لخدمة إمكانية الوصول. لو التطبيق بيرسم واجهة الفيديو "
                + "كسطح رسومي (canvas) ممكن النصوص تبقى قليلة أو مش موجودة، "
                + "وساعتها السجل فوق هيقول كده بدل ما يمثل إنه شغال. "
                + "الإعلانات بتتشاف زي ما هي — مفيش تخطي ولا محاكاة مشاهدة. "
                + "وخد بالك: تطبيقات المشاهدة مقابل مكافآت كتير منها المعروض "
                + "جواها ممكن ما يتحولش لفلوس حقيقية أبدًا — عشان كده المعروض "
                + "والمسحوب فعليًا منفصلين هنا.",
                14, MUTED, false);
        note.setPadding(dp(6), dp(10), dp(6), 0);
        root.addView(note);

        setContentView(scroll);
        refreshDash();
    }

    private void startWatch(String action) {
        Intent i = new Intent(this, WatchService.class).setAction(action);
        if (Build.VERSION.SDK_INT >= 26
                && !WatchService.ACT_STOP.equals(action)
                && !WatchService.ACT_PAUSE.equals(action)) {
            startForegroundService(i);
        } else {
            startService(i);
        }
        handler.postDelayed(this::refreshDash, 400);
    }

    private void episodeDone() {
        WatchStore.addEpisode(this);
        WatchStore.setStatusLine(this, "حلقة اكتملت ✔");
        Toast.makeText(this, "اتسجلت حلقة مكتملة ✔", Toast.LENGTH_SHORT).show();
        if (WatchStore.autoNext(this)) {
            // زر ميديا قياسي فقط — التطبيق نفسه يقرر يقبل ولا لأ
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) {
                am.dispatchMediaKeyEvent(new KeyEvent(
                        KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_NEXT));
                am.dispatchMediaKeyEvent(new KeyEvent(
                        KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_NEXT));
            }
        }
        refreshDash();
    }

    /** تحكم تشغيل قياسي بزر ميديا — التطبيق نفسه يقرر يقبل ولا لأ. */
    private void mediaKey(int keyCode, String label) {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (am != null) {
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
        }
        WatchStore.log(this, "🎛 بعت أمر " + label + " للتطبيق");
        Toast.makeText(this, label, Toast.LENGTH_SHORT).show();
    }

    private void requestSpeed(String sp) {
        WatchStore.setSpeedRequest(this, sp);
        WatchStore.log(this, "⏩ طلبت سرعة " + sp
                + "x — هتتختار لو التطبيق عارضها في إعداداته والجلسة شغالة");
        Toast.makeText(this, "طلب سرعة " + sp + "x اتسجل — افتح MixReels والجلسة شغالة",
                Toast.LENGTH_LONG).show();
    }

    private void editTarget(Button btn) {
        EditText et = input("دقائق (مثال 90)");
        et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("هدف الجلسة").setView(et)
                .setPositiveButton("حفظ", (d, w) -> {
                    try {
                        WatchStore.setTargetMinutes(this,
                                Integer.parseInt(et.getText().toString().trim()));
                    } catch (Exception ignored) {}
                    btn.setText("⏱ هدف الجلسة بالدقائق: "
                            + WatchStore.targetMinutes(this));
                }).setNegativeButton("إلغاء", null).show();
    }

    private void addMoney(boolean displayed) {
        EditText et = input("المبلغ (مثال 12.5)");
        et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(displayed ? "مكافأة معروضة" : "مبلغ اتسحب فعليًا")
                .setView(et)
                .setPositiveButton("تسجيل", (d, w) -> {
                    try {
                        double v = Double.parseDouble(et.getText().toString().trim());
                        if (displayed) WatchStore.addRewardsDisplayed(this, v);
                        else WatchStore.addRewardsWithdrawn(this, v);
                    } catch (Exception ignored) {}
                    refreshDash();
                }).setNegativeButton("إلغاء", null).show();
    }

    /** تطبيقات قابلة للتشغيل، فيديو/ترفيه أولًا (MixReels وغيره). */
    private List<ResolveInfo> launcherApps() {
        Intent main = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> all = getPackageManager()
                .queryIntentActivities(main, 0);
        String[] keys = {"mixreels", "video", "reel", "watch", "tv", "play",
                "youtube", "netflix", "shahid", "stream", "movie", "drama"};
        all.sort((a, b) -> {
            String la = label(a).toLowerCase(Locale.ROOT);
            String lb = label(b).toLowerCase(Locale.ROOT);
            int sa = 0, sb = 0;
            for (String k : keys) {
                if (la.contains(k) || a.activityInfo.packageName.contains(k)) sa++;
                if (lb.contains(k) || b.activityInfo.packageName.contains(k)) sb++;
            }
            return sb - sa;
        });
        return all;
    }

    private String label(ResolveInfo r) {
        return r.loadLabel(getPackageManager()).toString();
    }

    private void pickApps() {
        List<ResolveInfo> apps = launcherApps();
        String[] names = new String[apps.size()];
        boolean[] checked = new boolean[apps.size()];
        Set<String> selected = WatchStore.selectedApps(this);
        for (int i = 0; i < apps.size(); i++) {
            names[i] = label(apps.get(i));
            checked[i] = selected.contains(apps.get(i).activityInfo.packageName)
                    || (selected.isEmpty() && WatchAccessibilityService.MIXREELS_PKG
                            .equals(apps.get(i).activityInfo.packageName));
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("اختار تطبيقات المشاهدة")
                .setMultiChoiceItems(names, checked, (d, which, isChecked) ->
                        checked[which] = isChecked)
                .setPositiveButton("حفظ", (d, w) -> {
                    Set<String> out = new java.util.HashSet<>();
                    for (int i = 0; i < apps.size(); i++)
                        if (checked[i]) out.add(apps.get(i).activityInfo.packageName);
                    WatchStore.setSelectedApps(this, out);
                    Toast.makeText(this, "اتحفظ " + out.size() + " تطبيق",
                            Toast.LENGTH_SHORT).show();
                    refreshDash();
                }).setNegativeButton("إلغاء", null).show();
    }

    private void openSelectedApp() {
        Set<String> selected = WatchStore.selectedApps(this);
        if (selected.isEmpty()) {
            Toast.makeText(this, "اختار تطبيق الأول", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] pkgs = selected.toArray(new String[0]);
        String[] names = new String[pkgs.length];
        PackageManager pm = getPackageManager();
        for (int i = 0; i < pkgs.length; i++) {
            try {
                names[i] = pm.getApplicationLabel(
                        pm.getApplicationInfo(pkgs[i], 0)).toString();
            } catch (Exception e) { names[i] = pkgs[i]; }
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("افتح تطبيق")
                .setItems(names, (d, which) -> {
                    WatchStore.setCurrentApp(this, names[which]);
                    Intent launch = pm.getLaunchIntentForPackage(pkgs[which]);
                    if (launch != null) startActivity(launch);
                    else Toast.makeText(this, "مش قادر أفتحه",
                            Toast.LENGTH_SHORT).show();
                }).show();
    }

    private void refreshDash() {
        if (dashBox == null) return;
        dashBox.removeAllViews();
        String state = WatchStore.sessionState(this);
        String stateAr = "running".equals(state) ? "شغالة ▶"
                : "paused".equals(state) ? "متوقفة مؤقتًا ⏸" : "واقفة ⏹";
        row("حالة الجلسة", stateAr);
        row("الحالة", WatchStore.statusLine(this));
        row("التطبيق الحالي", WatchStore.currentApp(this));
        row("الحلقة الحالية", WatchStore.currentEpisode(this));
        row("وقت الجلسة", fmt(WatchStore.sessionSeconds(this)));
        row("إجمالي وقت المشاهدة", fmt(WatchStore.totalSeconds(this)));
        row("حلقات مكتملة", String.valueOf(WatchStore.completedEpisodes(this)));
        row("مكافآت معروضة", money(WatchStore.rewardsDisplayed(this)));
        row("اتسحب فعليًا", money(WatchStore.rewardsWithdrawn(this)));
        double hours = WatchStore.totalSeconds(this) / 3600.0;
        row("العائد الحقيقي/ساعة (مسحوب)",
                hours > 0.01 ? money(WatchStore.rewardsWithdrawn(this) / hours)
                        : "لسه بدري للحساب");
        row("المعروض/ساعة (مش مضمون)",
                hours > 0.01 ? money(WatchStore.rewardsDisplayed(this) / hours)
                        : "لسه بدري للحساب");
        row("خدمة الكشف", WatchAccessibilityService.isEnabled(this)
                ? "مفعّلة 👁" : "مش مفعّلة ⚠️");
        row("حالة التشغيل المكتشفة", WatchStore.playbackState(this));
        row("زر الحلقة التالية", WatchStore.nextButtonState(this));
        row("مكافأة معروضة على الشاشة", WatchStore.detectedRewards(this));
        row("ضغطات تلقائية الجلسة",
                String.valueOf(WatchStore.automationActions(this)));
        row("آخر كشف", WatchStore.lastEvent(this));
        long let = WatchStore.lastEventTime(this);
        row("وقت آخر كشف", let == 0 ? "—" : new java.text.SimpleDateFormat(
                "HH:mm:ss", Locale.ROOT).format(new java.util.Date(let)));
        row("تطبيقات مختارة", String.valueOf(WatchStore.selectedApps(this).size()));
        row("البطارية والحرارة", WatchService.batteryLine(this));
        row("استهلاك نت الجلسة",
                String.format(Locale.ROOT, "%.1f MB",
                        WatchStore.dataBytesSession(this) / 1048576.0));
        if (detectStatus != null) {
            detectStatus.setText(WatchAccessibilityService.isEnabled(this)
                    ? "👁 خدمة الكشف مفعّلة — افتح تطبيق مختار وهتشوف الكشف في السجل تحت"
                    : "⚠️ خدمة الكشف مش مفعّلة — من غيرها واتش مش هيشوف الحلقات");
        }
        if (logBox != null) {
            String log = WatchStore.eventLog(this);
            logBox.setText(log.isEmpty()
                    ? "لسه مفيش أحداث. فعّل خدمة الكشف، اختار MixReels، "
                    + "ابدأ جلسة وافتح التطبيق — كل كشف هيظهر هنا."
                    : log);
        }
    }

    /** موافقة صريحة قبل ما نفتح إعدادات إمكانية الوصول. */
    private void enableDetection() {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("تفعيل خدمة كشف إزميلي واتش")
                .setMessage("الخدمة هتقرأ نصوص الواجهة الظاهرة بس في تطبيقات "
                        + "المشاهدة اللي اخترتها بنفسك (زي MixReels): رقم الحلقة، "
                        + "زر الحلقة التالية، التحميل، خطأ الاتصال، والعملات "
                        + "المعروضة — وكل كشف بيتسجل في سجل تقدر تشوفه وتمسحه.\n\n"
                        + "مش هتقرأ أي تطبيق ما اخترتوش، ومش هتضغط إعلانات ولا "
                        + "تخطيها، ومفيش أي بيانات بتطلع بره تليفونك.\n\n"
                        + "الضغط التلقائي على زر التالي مقفول افتراضيًا ومش "
                        + "هيشتغل إلا لو شغّلته بنفسك وبدأت جلسة.\n\n"
                        + "في الشاشة الجاية اختار «إزميلي واتش (كشف الحلقات)» وفعّلها.")
                .setPositiveButton("فاهم، افتح الإعدادات", (d, w) -> {
                    WatchStore.setConsentShown(this);
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private String fmt(long sec) {
        return String.format(Locale.ROOT, "%d:%02d:%02d",
                sec / 3600, (sec % 3600) / 60, sec % 60);
    }

    private String money(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    @Override protected void onResume() {
        super.onResume();
        loop = true;
        handler.post(new Runnable() {
            @Override public void run() {
                if (!loop) return;
                refreshDash();
                handler.postDelayed(this, 2000);
            }
        });
    }

    @Override protected void onPause() {
        loop = false;
        super.onPause();
    }

    // ===== مكوّنات =====
    private LinearLayout card(int color) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(22));
        d.setStroke(dp(1), TEAL);
        c.setBackground(d);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        return c;
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(0, dp(8), 0, dp(8));
        return p;
    }

    private LinearLayout.LayoutParams lp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(0, dp(6), 0, dp(6));
        return p;
    }

    private LinearLayout.LayoutParams halfLp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p.setMargins(dp(4), dp(6), dp(4), dp(6));
        return p;
    }

    private TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(4), 0, dp(4));
        return t;
    }

    private void row(String label, String value) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        TextView l = text(label, 16, MUTED, false);
        r.addView(l, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView v = text(value, 16, TEAL_B, true);
        v.setGravity(Gravity.END);
        r.addView(v);
        dashBox.addView(r);
    }

    private Button baseBtn(String label, View.OnClickListener l, int bgColor) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(17);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{bgColor, PURPLE});
        d.setCornerRadius(dp(16));
        b.setBackground(d);
        b.setMinHeight(dp(56));
        b.setPadding(dp(16), dp(12), dp(16), dp(12));
        if (l != null) b.setOnClickListener(l);
        return b;
    }

    private Button primary(String label, View.OnClickListener l) {
        return baseBtn(label, l, TEAL);
    }

    private Button button(String label, View.OnClickListener l) {
        return baseBtn(label, l, Color.parseColor("#232F7D"));
    }

    private Switch styledSwitch(String label) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(16);
        s.setTextColor(Color.WHITE);
        s.setPadding(0, dp(8), 0, dp(8));
        return s;
    }

    private EditText input(String hint) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setTextColor(Color.WHITE);
        et.setHintTextColor(MUTED);
        return et;
    }

    /** لوجو متحرك: عين + زر تشغيل، بألوان تركوازي/بنفسجي ولمسة برتقالية. */
    static class EyeLogoView extends View {
        private float phase = 0f;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        EyeLogoView(android.content.Context c) { super(c); }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float pulse = 1f + 0.05f * (float) Math.sin(phase);
            // شكل العين
            Path eye = new Path();
            eye.moveTo(cx - w * 0.42f, cy);
            eye.quadTo(cx, cy - h * 0.85f * pulse, cx + w * 0.42f, cy);
            eye.quadTo(cx, cy + h * 0.85f * pulse, cx - w * 0.42f, cy);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(7f);
            paint.setColor(TEAL_B);
            canvas.drawPath(eye, paint);
            // القزحية
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(PURPLE);
            canvas.drawCircle(cx, cy, h * 0.30f * pulse, paint);
            paint.setColor(Color.parseColor("#0A1038"));
            canvas.drawCircle(cx, cy, h * 0.22f * pulse, paint);
            // مثلث التشغيل
            Path play = new Path();
            float r = h * 0.15f;
            play.moveTo(cx - r * 0.6f, cy - r);
            play.lineTo(cx - r * 0.6f, cy + r);
            play.lineTo(cx + r, cy);
            play.close();
            paint.setColor(ORANGE);
            canvas.drawPath(play, paint);
            phase += 0.08f;
            postInvalidateDelayed(50);
        }
    }
}
