package com.ahmed.izmilipad;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public class MainActivity extends Activity {
    // ثيم كحلي من خلفية اللوجو + تركوازي وبرتقالي منه
    private static final int BG = Color.parseColor("#101952");
    private static final int BG_DEEP = Color.parseColor("#0A1038");
    private static final int CARD = Color.parseColor("#1B2566");
    private static final int CARD_2 = Color.parseColor("#232F7D");
    private static final int STROKE = Color.parseColor("#33409A");
    private static final int TEAL = Color.parseColor("#0FB5A6");
    private static final int TEAL_BRIGHT = Color.parseColor("#1AD6C4");
    private static final int ORANGE = Color.parseColor("#FF8A3D");
    private static final int TEAL_DARK = Color.parseColor("#078374");
    private static final int ORANGE_DARK = Color.parseColor("#D95F0E");
    private static final int INK = Color.WHITE;
    private static final int MUTED = Color.parseColor("#C7CDF5");
    private static final int GREEN = Color.parseColor("#2ECC71");
    private static final int RED = Color.parseColor("#FF6B6B");
    private static final int AMBER = Color.parseColor("#FFB340");

    private LinearLayout statusBox;
    private LinearLayout profilesBox;
    private TextView autoStatus;
    private Button autoToggleBtn;
    private final android.os.Handler uiHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean uiLoop = false;

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window w = getWindow();
        w.setStatusBarColor(BG_DEEP);
        w.setNavigationBarColor(BG_DEEP);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{BG_DEEP, BG, Color.parseColor("#16206B")});
        scroll.setBackground(bg);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(20), dp(18), dp(32));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ===== الرأس: اللوجو كبير + العنوان =====
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setBackground(round(BG, dp(28), TEAL, dp(2)));
        logo.setClipToOutline(true);
        logo.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(28));
            }
        });
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(230), dp(230));
        logoLp.gravity = Gravity.CENTER_HORIZONTAL;
        logoLp.setMargins(0, dp(4), 0, dp(14));
        root.addView(logo, logoLp);

        TextView title = text("IzmiliPad", 34, INK, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title);
        TextView subtitle = text("دراع PS4 على eFootball 🎮", 19, TEAL_BRIGHT, true);
        subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle);
        TextView intro = text("تطبيقك الخاص: بدون إعلانات، ولا يقرأ محتوى الشاشة. "
                + "الإنترنت فقط لفحص التحديثات من GitHub عند الفتح. "
                + "خدمة إمكانية الوصول لالتقاط الدراع وتنفيذ اللمسات، ومحصورة في eFootball. "
                + "الطيار الآلي الاختياري يحلّل لقطات على الجهاز نفسه ولا يحفظها ولا يرسلها.",
                15, MUTED, false);
        intro.setGravity(Gravity.CENTER);
        intro.setLineSpacing(dp(3), 1f);
        intro.setPadding(dp(6), dp(8), dp(6), dp(2));
        root.addView(intro);

        // ===== بطاقة الحالة =====
        LinearLayout statusCard = card();
        TextView statusHead = text("📊 الحالة دلوقتي", 18, INK, true);
        statusCard.addView(statusHead);
        statusBox = new LinearLayout(this);
        statusBox.setOrientation(LinearLayout.VERTICAL);
        statusCard.addView(statusBox);
        root.addView(statusCard, cardLp());

        // ===== وضع اللعب: الزر البارز =====
        Button game = new Button(this);
        game.setText("🎮  وضع اللعب — شغّل كل حاجة وافتح eFootball");
        game.setTextSize(19);
        game.setTypeface(Typeface.DEFAULT_BOLD);
        game.setTextColor(INK);
        game.setAllCaps(false);
        GradientDrawable grad = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, new int[]{TEAL_DARK, ORANGE_DARK});
        grad.setCornerRadius(dp(20));
        game.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.parseColor("#55FFFFFF")), grad, null));
        game.setElevation(dp(6));
        game.setPadding(dp(16), dp(14), dp(16), dp(14));
        game.setOnClickListener(v -> gameMode());
        LinearLayout.LayoutParams gameLp = lp();
        gameLp.height = dp(66);
        gameLp.setMargins(0, dp(14), 0, dp(4));
        root.addView(game, gameLp);

        LinearLayout mapCard = card();
        Switch toggle = styledSwitch("تشغيل المابينج");
        toggle.setChecked(Buttons.mappingEnabled(this));
        toggle.setOnCheckedChangeListener((v, checked) -> {
            Buttons.setMappingEnabled(this, checked);
            if (!checked) Engine.releaseAll();
            refreshStatus();
        });
        mapCard.addView(toggle);
        root.addView(mapCard, cardLp());

        // ===== إزميلي واتش =====
        Button watch = primaryButton("👁  إزميلي واتش — جلسات مشاهدة", v ->
                startActivity(new Intent(this, WatchActivity.class)));
        LinearLayout.LayoutParams watchLp = lp();
        watchLp.height = dp(60);
        root.addView(watch, watchLp);

        // ===== التفعيل =====
        root.addView(section("🚀 التفعيل خطوة بخطوة"));
        LinearLayout actCard = card();
        actCard.addView(primaryButton("١) تفعيل خدمة إمكانية الوصول", v -> {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            Toast.makeText(this, "اختار IzmiliPad وفعّلها. لو ظهر «إعدادات مقيدة»: الإعدادات ← التطبيقات ← IzmiliPad ← ⋮ ← السماح بالإعدادات المقيدة",
                    Toast.LENGTH_LONG).show();
        }), lp());
        actCard.addView(button("٢) السماح بالظهور فوق التطبيقات (زر عائم/محرر)", v ->
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())))), lp());
        actCard.addView(button("٣) إظهار الزر العائم فوق اللعبة", v -> {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "اسمح بالظهور فوق التطبيقات أولًا (خطوة ٢)", Toast.LENGTH_LONG).show();
                return;
            }
            OverlayService.streamMode = false;
            Intent i = new Intent(this, OverlayService.class);
            i.putExtra("act", "stream_off");
            startService(i);
            Toast.makeText(this, "الزر العائم 🎮 هيظهر — اضغطه للقائمة", Toast.LENGTH_SHORT).show();
        }), lp());
        actCard.addView(button("٤) محرر أماكن الأزرار (سحب + إعدادات كل زر)", v -> {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "اسمح بالظهور فوق التطبيقات أولًا (خطوة ٢)", Toast.LENGTH_LONG).show();
                return;
            }
            startService(new Intent(this, EditorOverlayService.class));
            Toast.makeText(this, "افتح eFootball وادخل ماتش للمعايرة فوق أزرارها", Toast.LENGTH_LONG).show();
        }), lp());
        root.addView(actCard, cardLp());

        // ===== الطيار الآلي =====
        root.addView(section("🤖 الطيار الآلي (نموذج أولي)"));
        LinearLayout autoCard = card();
        autoCard.setBackground(round(Color.parseColor("#2A1E4D"), dp(22), AMBER, dp(1)));
        TextView autoWarn = text("⚠️ للتجربة ضد الكمبيوتر فقط. استخدامه أونلاين ضد ناس "
                + "يُعد غشًا عند كونامي وممكن يقفل حسابك نهائيًا. "
                + "ده نموذج بدائي: بيجري ورا الكرة ويمرر ويشوط بشكل بسيط، مش لاعب محترف. "
                + "كل التحليل على تليفونك محليًا بلا شبكة، واللقطات لا تُحفظ ولا تُرسل.",
                15, Color.parseColor("#FFE3B3"), false);
        autoWarn.setLineSpacing(dp(3), 1f);
        autoCard.addView(autoWarn);
        autoStatus = text(Autopilot.statusLine(), 15, MUTED, false);
        autoCard.addView(autoStatus);
        autoToggleBtn = primaryButton(Autopilot.running
                ? "⏹ إيقاف الطيار الآلي" : "▶ تشغيل الطيار الآلي", v -> toggleAutopilot());
        autoCard.addView(autoToggleBtn, lp());
        Switch dir = styledSwitch("الهجوم ناحية اليمين (مقفول = اليسار)");
        dir.setChecked(Autopilot.attackRight(this));
        dir.setOnCheckedChangeListener((v, c) -> Autopilot.setAttackRight(this, c));
        autoCard.addView(dir, lp());
        autoCard.addView(slider("حساسية كشف الكرة", 0, 100,
                Autopilot.sensitivity(this),
                v -> Autopilot.setSensitivity(this, v)));
        TextView autoHow = text("التجربة: فعّل خدمة إمكانية الوصول والظهور فوق التطبيقات، "
                + "ادخل ماتش ضد الكمبيوتر، ومن الزر العائم 🎮 اختار «تشغيل الطيار الآلي». "
                + "زر الإيقاف الأحمر وحالة ما يراه بيظهروا فوق الشاشة. "
                + "لو الكرة مش بتتشاف زوّد الحساسية، ولو بيغلط في خطوط الملعب قلّلها.",
                15, MUTED, false);
        autoHow.setLineSpacing(dp(3), 1f);
        autoCard.addView(autoHow);
        root.addView(autoCard, cardLp());

        // ===== وضع التوافق =====
        root.addView(section("⌨️ وضع التوافق (لوحة مفاتيح IzmiliPad)"));
        LinearLayout imeCard = card();
        TextView imeText = text("لو العصاية ما اشتغلتش من خدمة إمكانية الوصول على تليفونك، "
                + "لوحة المفاتيح دي مسار بديل بيستقبل حركة العصاية والأزرار أثناء اللعب. "
                + "فعّلها مرة واحدة من إعدادات لوحات المفاتيح، واختارها قبل الماتش، "
                + "وبعد اللعب ارجع للوحة مفاتيحك من الزر اللي فيها أو من أيقونة الكيبورد. "
                + "هي لا تكتب ولا تقرأ ما تكتبه.", 15, MUTED, false);
        imeText.setLineSpacing(dp(3), 1f);
        imeCard.addView(imeText);
        imeCard.addView(button("تفعيل لوحة مفاتيح IzmiliPad", v ->
                startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))), lp());
        imeCard.addView(button("اختيار لوحة المفاتيح الآن", v -> {
            InputMethodManager imm = (InputMethodManager)
                    getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showInputMethodPicker();
        }), lp());
        root.addView(imeCard, cardLp());

        // ===== البروفايلات =====
        root.addView(section("👤 البروفايلات"));
        LinearLayout profCard = card();
        profilesBox = new LinearLayout(this);
        profilesBox.setOrientation(LinearLayout.VERTICAL);
        profCard.addView(profilesBox);
        profCard.addView(primaryButton("➕ بروفايل جديد", v -> {
            EditText et = styledInput("اسم البروفايل");
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("بروفايل جديد").setView(et)
                    .setPositiveButton("إنشاء", (d, which) -> {
                        if (Buttons.addProfile(this, et.getText().toString()))
                            Toast.makeText(this, "اتعمل واتفعّل", Toast.LENGTH_SHORT).show();
                        else Toast.makeText(this, "الاسم فاضي أو موجود", Toast.LENGTH_SHORT).show();
                        refreshProfiles(); refreshStatus();
                    }).setNegativeButton("إلغاء", null).show();
        }), lp());
        profCard.addView(button("📋 نسخ البروفايل الحالي (JSON)", v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("IzmiliPad", Buttons.exportProfile(this)));
            Toast.makeText(this, "اتنسخ — الصقه في أي مكان لحفظه", Toast.LENGTH_SHORT).show();
        }), lp());
        profCard.addView(button("📥 استيراد بروفايل من نص JSON", v -> {
            EditText et = styledInput("الصق JSON هنا");
            et.setMinLines(4);
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("استيراد في البروفايل الحالي").setView(et)
                    .setPositiveButton("استيراد", (d, which) -> {
                        boolean ok = Buttons.importProfile(this, et.getText().toString());
                        Toast.makeText(this, ok ? "تم الاستيراد ✓" : "النص مش JSON صالح",
                                Toast.LENGTH_SHORT).show();
                        refreshStatus();
                    }).setNegativeButton("إلغاء", null).show();
        }), lp());
        root.addView(profCard, cardLp());

        // ===== الإعدادات =====
        root.addView(section("⚙️ الإعدادات"));
        LinearLayout setCard = card();
        setCard.addView(slider("حساسية العصاية", 30, 250,
                (int) (Buttons.sensitivity(this) * 100),
                v -> Buttons.setSensitivity(this, v / 100f)));
        setCard.addView(slider("المنطقة الميتة deadzone", 3, 45,
                (int) (Buttons.deadzone(this) * 100),
                v -> Buttons.setDeadzone(this, v / 100f)));
        setCard.addView(slider("شفافية تلميحات الأزرار", 20, 220, Buttons.hintAlpha(this),
                v -> { Buttons.setHintAlpha(this, v); refreshOverlayHints(); }));
        setCard.addView(slider("حجم تلميحات الأزرار", 50, 180,
                (int) (Buttons.hintSize(this) * 100),
                v -> { Buttons.setHintSize(this, v / 100f); refreshOverlayHints(); }));

        Switch hints = styledSwitch("إظهار تلميحات الأزرار أثناء اللعب");
        hints.setChecked(Buttons.hintsOn(this));
        hints.setOnCheckedChangeListener((v, c) -> {
            Buttons.setHintsOn(this, c); refreshOverlayHints();
        });
        setCard.addView(hints, lp());

        Switch vib = styledSwitch("اهتزاز خفيف عند ضغط زر");
        vib.setChecked(Buttons.vibrate(this));
        vib.setOnCheckedChangeListener((v, c) -> Buttons.setVibrate(this, c));
        setCard.addView(vib, lp());

        Switch cur = styledSwitch("المؤشر بالعصاية اليمين (مقفول = الشمال)");
        cur.setChecked(Buttons.cursorRightStick(this));
        cur.setOnCheckedChangeListener((v, c) -> Buttons.setCursorRightStick(this, c));
        setCard.addView(cur, lp());

        setCard.addView(button("↩️ إعادة أماكن وإعدادات البروفايل الحالي للافتراضي", v -> {
            Buttons.reset(this);
            Toast.makeText(this, "رجع الافتراضي", Toast.LENGTH_SHORT).show();
        }), lp());
        root.addView(setCard, cardLp());

        // ===== التحديثات =====
        root.addView(section("🔄 التحديثات"));
        LinearLayout updCard = card();
        String ver = "?";
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {}
        TextView verText = text("نسختك الحالية: v" + ver
                + " — التطبيق بيفحص التحديثات لوحده عند كل فتح، "
                + "ولو في أحدث هيظهرلك حوار والتنزيل والتثبيت من جوه التطبيق.",
                15, MUTED, false);
        verText.setLineSpacing(dp(3), 1f);
        updCard.addView(verText);
        updCard.addView(primaryButton("🔍 البحث عن آخر تحديث",
                v -> UpdateChecker.checkManual(this)), lp());
        root.addView(updCard, cardLp());

        // ===== دليل الأزرار + تحذير =====
        root.addView(section("🎮 دليل الأزرار"));
        LinearLayout guideCard = card();
        TextView guide = text("X تمرير • △ بينية • □ شوط • ○ عرضية (فليك) • R2 داش • "
                + "L1 تبديل • R1 ضغط • L2 تصويب بالعصاية اليمين أثناء الضغط • Options إيقاف • "
                + "L3 وضع المؤشر للقوائم • R3 التلميحات • العصاية الشمال حركة • الأسهم بديل.\n\n"
                + "من المحرر: ضغطة قصيرة على أي دائرة تفتح إعدادات زرها "
                + "(ضغط مطوّل/لمسة/فليك/تيربو/تبديل/تصويب/ماكرو خطوتين).\n\n"
                + "المابينج بيشتغل بس لما eFootball في المقدمة والتشغيل مفعّل — اقفله بعد اللعب.",
                15, MUTED, false);
        guide.setLineSpacing(dp(4), 1f);
        guideCard.addView(guide);
        root.addView(guideCard, cardLp());

        LinearLayout warnCard = card();
        warnCard.setBackground(round(Color.parseColor("#2A1E4D"), dp(22), AMBER, dp(1)));
        TextView warnHead = text("⚠️ تنبيه مهم", 17, AMBER, true);
        warnCard.addView(warnHead);
        TextView warn = text("كونامي حاصرة الدراع رسميًا في ضد الكمبيوتر وماتشات الأصدقاء؛ "
                + "استخدام مابّر في الديفيجن ضد قواعدها وممكن يعرّض الحساب للحظر.",
                15, Color.parseColor("#FFE3B3"), false);
        warn.setLineSpacing(dp(3), 1f);
        warnCard.addView(warn);
        root.addView(warnCard, cardLp());

        setContentView(scroll);
        refreshProfiles();
        UpdateChecker.check(this);
    }

    private void gameMode() {
        Buttons.setMappingEnabled(this, true);
        if (Settings.canDrawOverlays(this)) {
            OverlayService.streamMode = false;
            Intent i = new Intent(this, OverlayService.class);
            i.putExtra("act", "stream_off");
            startService(i);
        } else {
            Toast.makeText(this, "اسمح بالظهور فوق التطبيقات عشان الزر العائم", Toast.LENGTH_LONG).show();
        }
        if (PadService.instance == null)
            Toast.makeText(this, "فعّل خدمة إمكانية الوصول الأول (خطوة ١)", Toast.LENGTH_LONG).show();
        Intent g = getPackageManager().getLaunchIntentForPackage("jp.konami.pesam");
        if (g != null) startActivity(g);
        else Toast.makeText(this, "eFootball مش متثبتة", Toast.LENGTH_SHORT).show();
    }

    private void refreshOverlayHints() {
        if (OverlayService.instance != null) OverlayService.instance.refreshHints();
    }

    private void refreshProfiles() {
        if (profilesBox == null) return;
        profilesBox.removeAllViews();
        List<String> ps = Buttons.profiles(this);
        String active = Buttons.activeProfile(this);
        for (String name : ps) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            boolean isActive = name.equals(active);
            Button b = isActive
                    ? primaryButton("✔ " + name, null)
                    : button(name, null);
            b.setOnClickListener(v -> {
                Buttons.setActiveProfile(this, name);
                refreshProfiles(); refreshStatus(); refreshOverlayHints();
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            blp.setMargins(0, dp(5), 0, dp(5));
            row.addView(b, blp);
            if (ps.size() > 1) {
                Button del = new Button(this);
                del.setText("🗑");
                del.setTextSize(17);
                del.setTextColor(RED);
                del.setAllCaps(false);
                del.setBackground(ripple(round(CARD_2, dp(16), RED, dp(1))));
                del.setOnClickListener(v -> {
                    Buttons.deleteProfile(this, name);
                    refreshProfiles(); refreshStatus();
                });
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        dp(56), ViewGroup.LayoutParams.WRAP_CONTENT);
                dlp.setMargins(dp(8), dp(5), 0, dp(5));
                row.addView(del, dlp);
            }
            profilesBox.addView(row);
        }
    }

    private void toggleAutopilot() {
        if (Autopilot.running) {
            Autopilot.stop();
        } else {
            if (PadService.instance == null) {
                Toast.makeText(this, "فعّل خدمة إمكانية الوصول الأول (خطوة ١)", Toast.LENGTH_LONG).show();
                return;
            }
            if (Settings.canDrawOverlays(this)) {
                OverlayService.streamMode = false;
                Intent i = new Intent(this, OverlayService.class);
                i.putExtra("act", "autopilot");
                startService(i);
            }
            Autopilot.start(this);
            if (OverlayService.instance != null)
                OverlayService.instance.refreshAutopilotUi();
            Toast.makeText(this, "اشتغل — ادخل ماتش ضد الكمبيوتر", Toast.LENGTH_LONG).show();
        }
        refreshAutoUi();
    }

    private void refreshAutoUi() {
        if (autoStatus != null) autoStatus.setText(Autopilot.statusLine());
        if (autoToggleBtn != null) autoToggleBtn.setText(Autopilot.running
                ? "⏹ إيقاف الطيار الآلي" : "▶ تشغيل الطيار الآلي");
    }

    @Override
    protected void onResume() {
        super.onResume();
        // العملية بتفضل عايشة بسبب الخدمات، فالفحص عند كل رجوع للتطبيق
        // (مقيّد داخليًا بمرة كل 6 ساعات) مش بس عند إنشاء الشاشة
        UpdateChecker.check(this);
        refreshStatus();
        refreshProfiles();
        refreshAutoUi();
        if (!uiLoop) {
            uiLoop = true;
            uiHandler.post(new Runnable() {
                @Override public void run() {
                    if (!uiLoop) return;
                    refreshAutoUi();
                    uiHandler.postDelayed(this, 700);
                }
            });
        }
    }

    @Override
    protected void onPause() {
        uiLoop = false;
        super.onPause();
    }

    // ===== مكوّنات التصميم =====

    private GradientDrawable round(int fill, int radius, int stroke, int strokeW) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radius);
        if (strokeW > 0) d.setStroke(strokeW, stroke);
        return d;
    }

    private RippleDrawable ripple(GradientDrawable base) {
        return new RippleDrawable(
                ColorStateList.valueOf(Color.parseColor("#33FFFFFF")), base, null);
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(CARD, dp(22), STROKE, dp(1)));
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setElevation(dp(3));
        return c;
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(0, dp(8), 0, dp(8));
        return p;
    }

    private LinearLayout.LayoutParams lp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(0, dp(6), 0, dp(6));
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

    private TextView section(String s) {
        TextView t = text(s, 20, INK, true);
        t.setPadding(dp(4), dp(20), dp(4), dp(2));
        return t;
    }

    private Button baseButton(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(17);
        b.setAllCaps(false);
        b.setPadding(dp(16), dp(12), dp(16), dp(12));
        b.setMinHeight(dp(56));
        if (l != null) b.setOnClickListener(l);
        return b;
    }

    private Button primaryButton(String label, View.OnClickListener l) {
        Button b = baseButton(label, l);
        b.setTextColor(INK);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(ripple(round(TEAL_DARK, dp(16), TEAL_BRIGHT, dp(1))));
        b.setElevation(dp(3));
        return b;
    }

    private Button button(String label, View.OnClickListener l) {
        Button b = baseButton(label, l);
        b.setTextColor(INK);
        b.setBackground(ripple(round(CARD_2, dp(16), STROKE, dp(1))));
        return b;
    }

    private Switch styledSwitch(String label) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(17);
        s.setTextColor(INK);
        s.setPadding(0, dp(8), 0, dp(8));
        int[][] states = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(states,
                new int[]{ORANGE, Color.parseColor("#8A93C9")}));
        s.setTrackTintList(new ColorStateList(states,
                new int[]{TEAL, Color.parseColor("#39448C")}));
        return s;
    }

    private EditText styledInput(String hint) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setTextColor(INK);
        et.setHintTextColor(MUTED);
        et.setTextSize(17);
        et.setBackground(round(CARD_2, dp(14), STROKE, dp(1)));
        et.setPadding(dp(16), dp(14), dp(16), dp(14));
        return et;
    }

    private interface SliderAction { void apply(int v); }

    private LinearLayout slider(String label, int min, int max, int init, SliderAction a) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(6), 0, dp(6));
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        TextView t = text(label, 16, INK, false);
        head.addView(t, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView val = text(String.valueOf(init), 16, TEAL_BRIGHT, true);
        head.addView(val);
        box.addView(head);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, Math.min(max - min, init - min)));
        sb.setProgressTintList(ColorStateList.valueOf(TEAL));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#39448C")));
        sb.setThumbTintList(ColorStateList.valueOf(ORANGE));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                int v = p + min;
                val.setText(String.valueOf(v));
                a.apply(v);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(sb);
        return box;
    }

    private void statusRow(String label, String value, int valueColor) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(round(CARD_2, dp(14), 0, 0));
        row.setPadding(dp(14), dp(10), dp(14), dp(10));

        TextView dot = new TextView(this);
        dot.setText("●");
        dot.setTextSize(13);
        dot.setTextColor(valueColor);
        dot.setPadding(0, 0, dp(8), 0);
        row.addView(dot);

        TextView l = text(label, 16, MUTED, false);
        l.setPadding(0, 0, 0, 0);
        row.addView(l, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView v = text(value, 16, valueColor, true);
        v.setPadding(0, 0, 0, 0);
        v.setGravity(Gravity.END);
        row.addView(v);

        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(0, dp(4), 0, dp(4));
        statusBox.addView(row, p);
    }

    private void refreshStatus() {
        if (statusBox == null) return;
        boolean serviceOn = PadService.instance != null;
        String pad = null, battery = "";
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d == null) continue;
            int src = d.getSources();
            if ((src & InputDevice.SOURCE_GAMEPAD) != 0
                    || (src & InputDevice.SOURCE_JOYSTICK) != 0) {
                pad = d.getName();
                if (Build.VERSION.SDK_INT >= 31) {
                    try {
                        android.hardware.BatteryState bs = d.getBatteryState();
                        if (bs != null && bs.isPresent() && !Float.isNaN(bs.getCapacity()))
                            battery = " • 🔋 " + Math.round(bs.getCapacity() * 100) + "%";
                    } catch (Exception ignored) {}
                }
                break;
            }
        }
        boolean mapping = Buttons.mappingEnabled(this);
        statusBox.removeAllViews();
        statusRow("خدمة إمكانية الوصول",
                serviceOn ? "مفعّلة ✓" : "مش مفعّلة — خطوة ١",
                serviceOn ? GREEN : RED);
        statusRow("الدراع",
                pad != null ? pad + battery : "مش متصل",
                pad != null ? GREEN : AMBER);
        statusRow("البروفايل", Buttons.activeProfile(this), TEAL_BRIGHT);
        statusRow("المابينج", mapping ? "شغال ✓" : "مقفل",
                mapping ? GREEN : AMBER);
        if (Engine.gameForeground)
            statusRow("eFootball", "في المقدمة ✓", GREEN);
        statusRow("حركة العصاية — من الخدمة",
                Engine.sawMotionA11y ? "وصلت ✓" : "لسه",
                Engine.sawMotionA11y ? GREEN : MUTED);
        statusRow("حركة العصاية — لوحة التوافق",
                Engine.sawMotionIme ? "وصلت ✓" : "لسه",
                Engine.sawMotionIme ? GREEN : MUTED);
        statusRow("الطيار الآلي", Autopilot.running ? "شغال 🤖" : "واقف",
                Autopilot.running ? AMBER : MUTED);
        statusRow("آخر حدث",
                Engine.lastEvent + " (" + Engine.lastSource + ")", MUTED);
    }
}
