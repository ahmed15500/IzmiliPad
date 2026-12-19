package com.ahmed.izmilipad;

import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.graphics.Path;
import android.graphics.PointF;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.DisplayMetrics;
import android.view.KeyEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * محرك الإدخال المشترك: يستقبل أحداث الدراع من مسارين —
 * خدمة إمكانية الوصول (PadService) ولوحة مفاتيح التوافق (PadIME) —
 * ويحوّلها للمسات عبر GestureSink (الخدمة هي منفّذ dispatchGesture).
 * لا يقرأ شاشة ولا شبكة؛ فقط أحداث دراع وإعدادات محلية.
 */
public final class Engine {
    public interface GestureSink {
        boolean dispatch(GestureDescription g, GestureResult callback);
    }

    public interface GestureResult {
        void completed();
        void cancelled();
    }

    private static final long SEGMENT_MS = 110;
    private static final int STICK_ID = -1, TRIG_R = -2, TRIG_L = -3, CURSOR_TAP = -4;

    public static volatile Context ctx;
    public static volatile GestureSink sink;
    public static volatile boolean gameForeground = false;
    public static volatile boolean imeActive = false;
    public static volatile boolean cursorMode = false;
    public static volatile float cursorX = 0.5f, cursorY = 0.5f; // نسبي
    // تشخيص (فحص الدراع)
    public static volatile String lastEvent = "لسه مفيش أحداث";
    public static volatile String lastSource = "—";
    public static volatile float axLX, axLY, axRX, axRY, axLT, axRT;
    public static volatile boolean sawMotionA11y = false, sawMotionIme = false;

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final Map<Integer, Touch> touches = new HashMap<>();
    private static final Set<Integer> toggledOn = new HashSet<>();
    private static final Set<Integer> turboOn = new HashSet<>();
    private static boolean triggerR2 = false, triggerL2 = false;
    private static int aimTouchId = Integer.MIN_VALUE;
    private static PointF aimBase = null;

    private Engine() {}

    private static final class Touch {
        PointF current, prev;
        GestureDescription.StrokeDescription lastStroke;
        boolean released = false, chainRunning = false;
        Touch(PointF p) { current = p; prev = p; }
    }

    public static boolean active() {
        return ctx != null && sink != null && gameForeground
                && Buttons.mappingEnabled(ctx);
    }

    // ---------- تسجيل تشخيصي ----------
    private static void note(String source, String what) {
        lastSource = source;
        lastEvent = what;
    }

    public static String keyName(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_A: return "X";
            case KeyEvent.KEYCODE_BUTTON_B: return "○";
            case KeyEvent.KEYCODE_BUTTON_X: return "□";
            case KeyEvent.KEYCODE_BUTTON_Y: return "△";
            case KeyEvent.KEYCODE_BUTTON_L1: return "L1";
            case KeyEvent.KEYCODE_BUTTON_R1: return "R1";
            case KeyEvent.KEYCODE_BUTTON_L2: return "L2";
            case KeyEvent.KEYCODE_BUTTON_R2: return "R2";
            case KeyEvent.KEYCODE_BUTTON_START: return "Options";
            case KeyEvent.KEYCODE_BUTTON_SELECT: return "Share";
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return "L3";
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return "R3";
            case KeyEvent.KEYCODE_DPAD_UP: return "سهم فوق";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "سهم تحت";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "سهم شمال";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "سهم يمين";
            default: return KeyEvent.keyCodeToString(code);
        }
    }

    private static String buttonForKey(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_A: return Buttons.PASS;
            case KeyEvent.KEYCODE_BUTTON_Y: return Buttons.THROUGH;
            case KeyEvent.KEYCODE_BUTTON_X: return Buttons.SHOOT;
            case KeyEvent.KEYCODE_BUTTON_B: return Buttons.CROSS;
            case KeyEvent.KEYCODE_BUTTON_R2: return Buttons.DASH;
            case KeyEvent.KEYCODE_BUTTON_L1: return Buttons.SWITCH;
            case KeyEvent.KEYCODE_BUTTON_R1: return Buttons.MATCHUP;
            case KeyEvent.KEYCODE_BUTTON_L2: return Buttons.L2;
            case KeyEvent.KEYCODE_BUTTON_START: return Buttons.PAUSE;
            default: return null;
        }
    }

    private static boolean isDpad(int code) {
        return code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN
                || code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT;
    }

    // ---------- الأزرار ----------
    /** يرجع true لو استهلك الحدث. */
    public static boolean handleKey(String source, int code, int action, int repeat) {
        note(source, "زر " + keyName(code)
                + (action == KeyEvent.ACTION_DOWN ? " نزل" : " اترفع"));
        if (!active()) return false;
        if (repeat > 0) return buttonForKey(code) != null || isDpad(code);

        // L3 يبدّل وضع المؤشر، R3 يبدّل التلميحات
        if (code == KeyEvent.KEYCODE_BUTTON_THUMBL && action == KeyEvent.ACTION_DOWN) {
            cursorMode = !cursorMode;
            note(source, "وضع المؤشر " + (cursorMode ? "اشتغل" : "اتقفل"));
            return true;
        }
        if (code == KeyEvent.KEYCODE_BUTTON_THUMBR && action == KeyEvent.ACTION_DOWN) {
            Buttons.setHintsOn(ctx, !Buttons.hintsOn(ctx));
            return true;
        }

        String btn = buttonForKey(code);
        if (btn == null && !isDpad(code)) return false;

        if (action == KeyEvent.ACTION_DOWN) {
            buzz();
            if (cursorMode && Buttons.PASS.equals(btn)) {
                tapAt(CURSOR_TAP, new PointF(cursorX * screenW(), cursorY * screenH()));
            } else if (isDpad(code)) {
                dpadDown(code);
            } else {
                buttonDown(code, btn);
            }
        } else if (action == KeyEvent.ACTION_UP) {
            buttonUp(code, btn);
        }
        return true;
    }

    private static void buttonDown(int id, String btn) {
        int act = Buttons.action(ctx, btn);
        PointF p = point(btn);
        switch (act) {
            case Buttons.ACT_TAP:
                tapAt(id, p);
                break;
            case Buttons.ACT_FLICK:
                flick(p, Buttons.flickDir(ctx, btn), Buttons.flickDist(ctx, btn));
                break;
            case Buttons.ACT_TURBO:
                turboOn.add(id);
                turboStep(id, btn);
                break;
            case Buttons.ACT_TOGGLE:
                if (toggledOn.contains(id)) {
                    toggledOn.remove(id);
                    pressUp(id);
                } else {
                    toggledOn.add(id);
                    pressDown(id, p);
                }
                break;
            case Buttons.ACT_AIM:
                aimTouchId = id;
                aimBase = p;
                pressDown(id, p);
                break;
            case Buttons.ACT_MACRO:
                // خطوة ١: فليك، خطوة ٢ بعدها: لمسة في نفس النقطة
                flick(p, Buttons.flickDir(ctx, btn), Buttons.flickDist(ctx, btn));
                handler.postDelayed(() -> tapAt(id, point(btn)), 200);
                break;
            default: // ACT_HOLD
                pressDown(id, p);
        }
    }

    private static void buttonUp(int id, String btn) {
        if (btn == null) { pressUp(id); return; } // أسهم
        int act = Buttons.action(ctx, btn);
        if (act == Buttons.ACT_TURBO) turboOn.remove(id);
        if (act == Buttons.ACT_AIM && aimTouchId == id) {
            aimTouchId = Integer.MIN_VALUE;
            aimBase = null;
        }
        if (act == Buttons.ACT_HOLD || act == Buttons.ACT_AIM) pressUp(id);
        // TAP/FLICK/MACRO/TOGGLE لا تحتاج رفعًا
    }

    private static void turboStep(final int id, final String btn) {
        if (!turboOn.contains(id) || !active()) return;
        tapAt(id, point(btn));
        handler.postDelayed(() -> turboStep(id, btn), Buttons.turboMs(ctx, btn));
    }

    // ---------- العصايات والتريجرز ----------
    public static void handleMotion(String source, float lx, float ly,
                                    float rx, float ry, float lt, float rt) {
        if ("IME".equals(source)) sawMotionIme = true; else sawMotionA11y = true;
        axLX = lx; axLY = ly; axRX = rx; axRY = ry; axLT = lt; axRT = rt;
        note(source, String.format(java.util.Locale.US,
                "عصاية شمال %.2f,%.2f يمين %.2f,%.2f", lx, ly, rx, ry));
        if (!active()) return;

        // التريجرز قد تصل كمحاور بدل أزرار
        if (rt > 0.35f && !triggerR2) { triggerR2 = true; buttonDown(TRIG_R, Buttons.DASH); }
        if (rt < 0.15f && triggerR2) { triggerR2 = false; buttonUp(TRIG_R, Buttons.DASH); }
        if (lt > 0.35f && !triggerL2) { triggerL2 = true; buttonDown(TRIG_L, Buttons.L2); }
        if (lt < 0.15f && triggerL2) { triggerL2 = false; buttonUp(TRIG_L, Buttons.L2); }

        float dz = Buttons.deadzone(ctx);
        float sens = Buttons.sensitivity(ctx);

        // وضع المؤشر: العصاية المختارة تحرك المؤشر
        if (cursorMode) {
            float cx = Buttons.cursorRightStick(ctx) ? rx : lx;
            float cy = Buttons.cursorRightStick(ctx) ? ry : ly;
            if (Math.hypot(cx, cy) > dz) {
                cursorX = Buttons.clamp(cursorX + cx * 0.012f * sens);
                cursorY = Buttons.clamp(cursorY + cy * 0.012f * sens);
            }
            if (Buttons.cursorRightStick(ctx)) return; // الشمال تفضل للحركة؟ لا: المؤشر للمنيو
        }

        // Skill aiming: العصاية اليمين تحرك نقطة اللمس المثبتة
        if (aimTouchId != Integer.MIN_VALUE && aimBase != null) {
            Touch t = touches.get(aimTouchId);
            if (t != null && Math.hypot(rx, ry) > dz) {
                float r = Math.min(screenW(), screenH()) * 0.22f * sens;
                t.released = false;
                t.current = new PointF(aimBase.x + rx * r, aimBase.y + ry * r);
            }
        }

        // العصاية الشمال -> لمسة مستمرة من مركز العصاية الافتراضية
        float mag = (float) Math.hypot(lx, ly);
        if (mag < dz) {
            if (touches.containsKey(STICK_ID)) pressUp(STICK_ID);
            return;
        }
        if (mag > 1f) { lx /= mag; ly /= mag; mag = 1f; }
        PointF center = point(Buttons.STICK);
        float radius = Math.min(screenW(), screenH()) * 0.13f * sens;
        PointF target = new PointF(center.x + lx * radius, center.y + ly * radius);
        Touch t = touches.get(STICK_ID);
        if (t == null) {
            Touch nt = new Touch(center);
            touches.put(STICK_ID, nt);
            startChain(STICK_ID, nt);
            nt.current = target;
        } else {
            t.released = false;
            t.current = target;
        }
    }

    // ---------- محرك اللمس ----------
    private static PointF point(String btn) {
        return new PointF(Buttons.x(ctx, btn) * screenW(), Buttons.y(ctx, btn) * screenH());
    }

    private static int screenW() {
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        return dm.widthPixels;
    }

    private static int screenH() {
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        return dm.heightPixels;
    }

    private static void buzz() {
        if (ctx == null || !Buttons.vibrate(ctx)) return;
        try {
            Vibrator v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null) return;
            if (Build.VERSION.SDK_INT >= 26)
                v.vibrate(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE));
            else v.vibrate(18);
        } catch (Exception ignored) {}
    }

    private static void tapAt(int id, PointF p) {
        Path path = new Path();
        path.moveTo(p.x, p.y);
        path.lineTo(p.x, p.y);
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 60)).build();
        sink.dispatch(g, null);
    }

    private static void flick(PointF p, int dir, float dist) {
        float d = dist * screenH();
        float ex = p.x, ey = p.y;
        if (dir == Buttons.DIR_UP) ey -= d;
        if (dir == Buttons.DIR_DOWN) ey += d;
        if (dir == Buttons.DIR_LEFT) ex -= d;
        if (dir == Buttons.DIR_RIGHT) ex += d;
        ex = Math.max(10f, Math.min(screenW() - 10f, ex));
        ey = Math.max(10f, Math.min(screenH() - 10f, ey));
        Path path = new Path();
        path.moveTo(p.x, p.y);
        path.lineTo(ex, ey);
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 90)).build();
        sink.dispatch(g, null);
    }

    private static void pressDown(int id, PointF p) {
        if (touches.containsKey(id)) return;
        Touch t = new Touch(p);
        touches.put(id, t);
        startChain(id, t);
    }

    private static void pressUp(int id) {
        Touch t = touches.get(id);
        if (t != null) t.released = true;
    }

    private static void dpadDown(int code) {
        PointF c = point(Buttons.STICK);
        float r = Math.min(screenW(), screenH()) * 0.13f * Buttons.sensitivity(ctx);
        PointF target = new PointF(c.x, c.y);
        if (code == KeyEvent.KEYCODE_DPAD_UP) target.y -= r;
        if (code == KeyEvent.KEYCODE_DPAD_DOWN) target.y += r;
        if (code == KeyEvent.KEYCODE_DPAD_LEFT) target.x -= r;
        if (code == KeyEvent.KEYCODE_DPAD_RIGHT) target.x += r;
        Touch t = new Touch(new PointF(c.x, c.y));
        touches.put(code, t);
        startChain(code, t);
        t.current = target;
    }

    private static void startChain(final int id, final Touch t) {
        if (t.chainRunning) return;
        t.chainRunning = true;
        dispatchSegment(id, t);
    }

    private static void dispatchSegment(final int id, final Touch t) {
        Path path = new Path();
        path.moveTo(t.prev.x, t.prev.y);
        path.lineTo(t.current.x, t.current.y);
        t.prev = t.current;
        GestureDescription.StrokeDescription stroke = (t.lastStroke == null)
                ? new GestureDescription.StrokeDescription(path, 0, SEGMENT_MS, true)
                : t.lastStroke.continueStroke(path, 0, SEGMENT_MS, true);
        t.lastStroke = stroke;
        GestureDescription g = new GestureDescription.Builder().addStroke(stroke).build();
        boolean ok = sink.dispatch(g, new GestureResult() {
            @Override public void completed() { next(id, t); }
            @Override public void cancelled() {
                handler.postDelayed(() -> next(id, t), 60);
            }
        });
        if (!ok) handler.postDelayed(() -> next(id, t), 80);
    }

    private static void next(final int id, final Touch t) {
        if (touches.get(id) != t) return;
        if (!t.released) {
            dispatchSegment(id, t);
            return;
        }
        Path path = new Path();
        path.moveTo(t.current.x, t.current.y);
        path.lineTo(t.current.x, t.current.y);
        if (t.lastStroke != null) {
            GestureDescription.StrokeDescription end =
                    t.lastStroke.continueStroke(path, 0, 40, false);
            sink.dispatch(new GestureDescription.Builder().addStroke(end).build(), null);
        }
        touches.remove(id);
        t.chainRunning = false;
    }

    /** إيقاف كل اللمسات فورًا (عند إيقاف المابينج/وضع البث). */
    public static void releaseAll() {
        for (Touch t : touches.values()) t.released = true;
        toggledOn.clear();
        turboOn.clear();
        triggerR2 = triggerL2 = false;
        aimTouchId = Integer.MIN_VALUE;
        aimBase = null;
    }
}
