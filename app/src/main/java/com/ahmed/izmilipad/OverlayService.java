package com.ahmed.izmilipad;

import android.app.Service;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * الزر العائم وقائمته + تلميحات الأزرار + المؤشر + فحص الدراع.
 * التلميحات والمؤشر FLAG_NOT_TOUCHABLE فلا يحجبان لمس الشاشة (اللمس والدراع معًا).
 */
public class OverlayService extends Service {
    public static volatile OverlayService instance;
    public static volatile boolean streamMode = false;

    private WindowManager wm;
    private View floatBtn, menuView, hintsView, cursorView, checkView;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean checkRunning = false;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        instance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        String act = intent != null ? intent.getStringExtra("act") : null;
        if ("stream_off".equals(act)) { streamMode = false; showFloat(); refreshHints(); }
        else if ("hide".equals(act)) { removeAll(); }
        else { showFloat(); refreshHints(); }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        removeAll();
        if (instance == this) instance = null;
        super.onDestroy();
    }

    private WindowManager.LayoutParams lp(int w, int h, boolean touchable) {
        int f = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        if (!touchable) f |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, f,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        return p;
    }

    private void safeAdd(View v, WindowManager.LayoutParams p) {
        try { wm.addView(v, p); }
        catch (Exception e) {
            Toast.makeText(this, "لازم تسمح بالظهور فوق التطبيقات أولًا", Toast.LENGTH_LONG).show();
        }
    }

    private void safeRemove(View v) {
        if (v != null) try { wm.removeView(v); } catch (Exception ignored) {}
    }

    private void removeAll() {
        checkRunning = false;
        safeRemove(floatBtn); floatBtn = null;
        safeRemove(menuView); menuView = null;
        safeRemove(hintsView); hintsView = null;
        safeRemove(cursorView); cursorView = null;
        safeRemove(checkView); checkView = null;
    }

    // ---------- الزر العائم ----------
    private void showFloat() {
        if (floatBtn != null || streamMode) return;
        Button b = new Button(this);
        b.setText("🎮");
        b.setTextSize(20);
        b.setBackgroundColor(Color.argb(200, 25, 25, 35));
        b.setTextColor(Color.WHITE);
        final WindowManager.LayoutParams p = lp(150, 150, true);
        p.x = 30; p.y = 300;
        final float[] down = new float[4];
        b.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    down[0] = e.getRawX(); down[1] = e.getRawY();
                    down[2] = p.x; down[3] = p.y;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    p.x = (int) (down[2] + e.getRawX() - down[0]);
                    p.y = (int) (down[3] + e.getRawY() - down[1]);
                    try { wm.updateViewLayout(v, p); } catch (Exception ignored) {}
                    return true;
                case MotionEvent.ACTION_UP:
                    if (Math.hypot(e.getRawX() - down[0], e.getRawY() - down[1]) < 25)
                        toggleMenu();
                    return true;
            }
            return false;
        });
        floatBtn = b;
        safeAdd(b, p);
        ensureCursorLoop();
    }

    // ---------- القائمة ----------
    private void toggleMenu() {
        if (menuView != null) { safeRemove(menuView); menuView = null; return; }
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        col.setBackgroundColor(Color.argb(235, 18, 18, 26));
        col.setPadding(28, 28, 28, 28);

        TextView head = new TextView(this);
        head.setText("IzmiliPad — " + Buttons.activeProfile(this));
        head.setTextColor(Color.WHITE);
        head.setTextSize(17);
        col.addView(head);

        col.addView(menuBtn("✏️ تعديل الأزرار", v -> {
            closeMenu();
            startService(new Intent(this, EditorOverlayService.class));
        }));
        col.addView(menuBtn(Buttons.mappingEnabled(this) ? "⏸ إيقاف المابينج" : "▶ استئناف المابينج", v -> {
            boolean now = !Buttons.mappingEnabled(this);
            Buttons.setMappingEnabled(this, now);
            if (!now) Engine.releaseAll();
            closeMenu();
            Toast.makeText(this, now ? "المابينج شغال" : "المابينج واقف", Toast.LENGTH_SHORT).show();
        }));
        col.addView(menuBtn("🔀 تبديل البروفايل", v -> {
            java.util.List<String> ps = Buttons.profiles(this);
            int i = ps.indexOf(Buttons.activeProfile(this));
            String next = ps.get((i + 1) % ps.size());
            Buttons.setActiveProfile(this, next);
            refreshHints();
            closeMenu();
            Toast.makeText(this, "البروفايل: " + next, Toast.LENGTH_SHORT).show();
        }));
        col.addView(menuBtn(Engine.cursorMode ? "🖱 قفل وضع المؤشر" : "🖱 وضع المؤشر (قوائم)", v -> {
            Engine.cursorMode = !Engine.cursorMode;
            closeMenu();
        }));
        col.addView(menuBtn(Buttons.hintsOn(this) ? "👁 إخفاء تلميحات الأزرار" : "👁 إظهار تلميحات الأزرار", v -> {
            Buttons.setHintsOn(this, !Buttons.hintsOn(this));
            refreshHints();
            closeMenu();
        }));
        col.addView(menuBtn("🎨 المظهر: شفافية/حجم التلميحات", v -> {
            int a = Buttons.hintAlpha(this);
            Buttons.setHintAlpha(this, a >= 200 ? 50 : a + 50);
            float s = Buttons.hintSize(this);
            Buttons.setHintSize(this, s >= 1.6f ? 0.7f : s + 0.3f);
            refreshHints();
            closeMenu();
            Toast.makeText(this, "شفافية " + Buttons.hintAlpha(this)
                    + " • حجم " + Buttons.hintSize(this), Toast.LENGTH_SHORT).show();
        }));
        col.addView(menuBtn("🔍 فحص الدراع", v -> { closeMenu(); toggleCheck(); }));
        col.addView(menuBtn("📺 وضع البث (إخفاء كل حاجة)", v -> {
            streamMode = true;
            removeAll();
            Toast.makeText(this, "وضع البث: ارجع من تطبيق IzmiliPad لإظهاره", Toast.LENGTH_LONG).show();
        }));
        col.addView(menuBtn("🙈 إخفاء الزر العائم", v -> {
            closeMenu();
            safeRemove(floatBtn); floatBtn = null;
            Toast.makeText(this, "ارجع من تطبيق IzmiliPad لإظهاره", Toast.LENGTH_SHORT).show();
        }));
        col.addView(menuBtn("⚙️ الإعدادات", v -> {
            closeMenu();
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        }));
        col.addView(menuBtn("✖ إغلاق القائمة", v -> closeMenu()));

        ScrollView sc = new ScrollView(this);
        sc.addView(col);
        WindowManager.LayoutParams p = lp(640, WindowManager.LayoutParams.WRAP_CONTENT, true);
        p.x = 190; p.y = 200;
        menuView = sc;
        safeAdd(sc, p);
    }

    private Button menuBtn(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(16);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.setMargins(0, 6, 0, 6);
        b.setLayoutParams(p);
        return b;
    }

    private void closeMenu() { safeRemove(menuView); menuView = null; }

    // ---------- تلميحات الأزرار (لا تحجب اللمس) ----------
    public void refreshHints() {
        safeRemove(hintsView); hintsView = null;
        if (streamMode || !Buttons.hintsOn(this)) return;
        hintsView = new HintsView();
        safeAdd(hintsView, lp(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT, false));
    }

    private final class HintsView extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        HintsView() {
            super(OverlayService.this);
            text.setColor(Color.WHITE);
            text.setTextAlign(Paint.Align.CENTER);
        }
        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            float r = Math.min(w, h) * 0.055f * Buttons.hintSize(getContext());
            text.setTextSize(r * 0.55f);
            fill.setColor(Color.argb(Buttons.hintAlpha(getContext()), 30, 110, 200));
            for (String[] b : Buttons.ALL) {
                float cx = Buttons.x(getContext(), b[0]) * w;
                float cy = Buttons.y(getContext(), b[0]) * h;
                c.drawCircle(cx, cy, r, fill);
                c.drawText(b[1], cx, cy + r * 0.2f, text);
            }
        }
    }

    // ---------- المؤشر ----------
    private boolean cursorLoop = false;
    private void ensureCursorLoop() {
        if (cursorLoop) return;
        cursorLoop = true;
        handler.post(new Runnable() {
            @Override public void run() {
                if (instance == null) { cursorLoop = false; return; }
                if (Engine.cursorMode && !streamMode) {
                    if (cursorView == null) {
                        cursorView = new CursorView();
                        safeAdd(cursorView, lp(WindowManager.LayoutParams.MATCH_PARENT,
                                WindowManager.LayoutParams.MATCH_PARENT, false));
                    }
                    cursorView.invalidate();
                } else if (cursorView != null) {
                    safeRemove(cursorView); cursorView = null;
                }
                handler.postDelayed(this, 50);
            }
        });
    }

    private final class CursorView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        CursorView() { super(OverlayService.this); }
        @Override protected void onDraw(Canvas c) {
            float x = Engine.cursorX * getWidth(), y = Engine.cursorY * getHeight();
            p.setColor(Color.argb(230, 255, 200, 0));
            c.drawCircle(x, y, 26f, p);
            p.setColor(Color.BLACK);
            c.drawCircle(x, y, 8f, p);
        }
    }

    // ---------- فحص الدراع ----------
    private void toggleCheck() {
        if (checkView != null) {
            checkRunning = false;
            safeRemove(checkView); checkView = null;
            return;
        }
        final TextView tv = new TextView(this);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(16);
        tv.setBackgroundColor(Color.argb(230, 15, 15, 22));
        tv.setPadding(30, 24, 30, 24);
        tv.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        tv.setOnClickListener(v -> toggleCheck());
        WindowManager.LayoutParams p = lp(760, WindowManager.LayoutParams.WRAP_CONTENT, true);
        p.x = 60; p.y = 60;
        checkView = tv;
        safeAdd(tv, p);
        checkRunning = true;
        handler.post(new Runnable() {
            @Override public void run() {
                if (!checkRunning || checkView == null) return;
                tv.setText(String.format(java.util.Locale.US,
                        "فحص الدراع (اضغط للإغلاق)\nآخر حدث: %s\nالمصدر: %s\n"
                        + "عصاية شمال: %.2f , %.2f\nعصاية يمين: %.2f , %.2f\n"
                        + "L2: %.2f   R2: %.2f\nحركة وصلت من الخدمة: %s • من IME: %s\n"
                        + "اللعبة في المقدمة: %s • المابينج: %s",
                        Engine.lastEvent, Engine.lastSource,
                        Engine.axLX, Engine.axLY, Engine.axRX, Engine.axRY,
                        Engine.axLT, Engine.axRT,
                        Engine.sawMotionA11y ? "أيوه ✓" : "لسه لأ",
                        Engine.sawMotionIme ? "أيوه ✓" : "لسه لأ",
                        Engine.gameForeground ? "أيوه" : "لأ",
                        Buttons.mappingEnabled(OverlayService.this) ? "شغال" : "واقف"));
                handler.postDelayed(this, 200);
            }
        });
    }
}
