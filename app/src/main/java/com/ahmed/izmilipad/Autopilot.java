package com.ahmed.izmilipad;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.Bitmap;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;

import java.util.concurrent.Executor;

/**
 * الطيار الآلي (نموذج أولي بدائي — للتجربة ضد الكمبيوتر فقط).
 * كل شيء على الجهاز: لقطة شاشة دورية عبر خدمة إمكانية الوصول،
 * تحليل بكسلات بسيط على نسخة مصغّرة، وقرار فوري بلا أي شبكة.
 * اللقطة لا تُحفظ ولا تُرسل لأي مكان؛ تُحلَّل في الذاكرة وتُرمى.
 */
public final class Autopilot {
    public static volatile boolean running = false;
    public static volatile boolean ballFound = false;
    public static volatile float ballX = -1f, ballY = -1f;      // نسبي 0-1
    public static volatile boolean markerFound = false;
    public static volatile float markerX = -1f, markerY = -1f;  // مؤشر اللاعب
    public static volatile String lastDecision = "لسه ما بدأش";
    public static volatile float fps = 0f;
    public static volatile String lastError = "";

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final Executor mainExec = r -> handler.post(r);
    private static boolean shotInFlight = false;
    private static long lastShotAt = 0, lastPassAt = 0, lastShootAt = 0, lastPressAt = 0;
    private static float prevBallX = -1f;
    private static long prevBallAt = 0;
    private static int missStreak = 0;

    private Autopilot() {}

    public static boolean attackRight(Context c) {
        return Buttons.prefs(c).getBoolean("auto_attack_right", true);
    }

    public static void setAttackRight(Context c, boolean v) {
        Buttons.prefs(c).edit().putBoolean("auto_attack_right", v).apply();
    }

    /** حساسية كشف الكرة 0-100 (أعلى = يقبل أبيض أبهت). */
    public static int sensitivity(Context c) {
        return Buttons.prefs(c).getInt("auto_sens", 50);
    }

    public static void setSensitivity(Context c, int v) {
        Buttons.prefs(c).edit().putInt("auto_sens",
                Math.max(0, Math.min(100, v))).apply();
    }

    public static synchronized void start(Context ctx) {
        if (running) return;
        Engine.ctx = ctx.getApplicationContext();
        running = true;
        missStreak = 0;
        lastDecision = "بدأ — بيدوّر على الكرة";
        lastError = "";
        handler.post(Autopilot::loop);
    }

    public static synchronized void stop() {
        running = false;
        ballFound = false;
        lastDecision = "واقف";
        Engine.autoReleaseAll();
    }

    private static void loop() {
        if (!running) return;
        PadService svc = PadService.instance;
        if (svc == null) {
            lastError = "خدمة إمكانية الوصول مش مفعّلة";
            lastDecision = "مستني الخدمة";
            handler.postDelayed(Autopilot::loop, 600);
            return;
        }
        if (Build.VERSION.SDK_INT < 30) {
            lastError = "الطيار الآلي محتاج أندرويد 11+";
            stop();
            return;
        }
        if (shotInFlight) {
            handler.postDelayed(Autopilot::loop, 60);
            return;
        }
        shotInFlight = true;
        try {
            svc.takeScreenshot(Display.DEFAULT_DISPLAY, mainExec,
                    new AccessibilityService.TakeScreenshotCallback() {
                        @Override
                        public void onSuccess(AccessibilityService.ScreenshotResult result) {
                            shotInFlight = false;
                            try {
                                HardwareBuffer hb = result.getHardwareBuffer();
                                Bitmap hw = Bitmap.wrapHardwareBuffer(hb, result.getColorSpace());
                                if (hw != null) {
                                    Bitmap bmp = hw.copy(Bitmap.Config.ARGB_8888, false);
                                    hw.recycle();
                                    if (bmp != null) {
                                        analyze(bmp);
                                        bmp.recycle();
                                    }
                                }
                                hb.close();
                            } catch (Exception e) {
                                lastError = "تحليل اللقطة فشل";
                            }
                            long now = System.currentTimeMillis();
                            if (lastShotAt > 0)
                                fps = 1000f / Math.max(1, now - lastShotAt);
                            lastShotAt = now;
                            if (running) handler.postDelayed(Autopilot::loop, 120);
                        }

                        @Override
                        public void onFailure(int errorCode) {
                            shotInFlight = false;
                            lastError = "اللقطة اترفضت (كود " + errorCode + ")";
                            lastDecision = "مش قادر أشوف الشاشة";
                            Engine.autoReleaseAll();
                            if (running) handler.postDelayed(Autopilot::loop, 700);
                        }
                    });
        } catch (Exception e) {
            shotInFlight = false;
            lastError = "اللقطة فشلت";
            if (running) handler.postDelayed(Autopilot::loop, 700);
        }
    }

    // ---------- تحليل الصورة ----------
    private static void analyze(Bitmap full) {
        Context ctx = Engine.ctx;
        if (ctx == null) return;
        int W = 240;
        int H = Math.max(60, full.getHeight() * W / Math.max(1, full.getWidth()));
        Bitmap small = Bitmap.createScaledBitmap(full, W, H, true);
        int[] px = new int[W * H];
        small.getPixels(px, 0, W, 0, 0, W, H);
        small.recycle();

        int sens = sensitivity(ctx);                 // 0..100
        int brightMin = 235 - sens;                  // 235..135
        // شبكة خلايا 4px: نجمع البكسلات البيضاء المحاطة بعشب أخضر
        int cw = W / 4, ch = H / 4;
        int[] cell = new int[cw * ch];
        int[] yellow = new int[cw * ch];
        for (int y = 2; y < H - 2; y++) {
            float ny = (float) y / H;
            if (ny < 0.10f || ny > 0.92f) continue;  // شريط النتيجة فوق
            for (int x = 2; x < W - 2; x++) {
                float nx = (float) x / W;
                // استبعاد مناطق أزرار اللمس والعصاية الافتراضية
                if (nx > 0.76f && ny > 0.42f) continue;
                if (nx < 0.24f && ny > 0.42f) continue;
                int p = px[y * W + x];
                int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
                int mx = Math.max(r, Math.max(g, b));
                int mn = Math.min(r, Math.min(g, b));
                boolean white = mn >= brightMin && (mx - mn) <= 45;
                boolean yel = r > 190 && g > 160 && b < 110;
                if (!white && !yel) continue;
                // جار أخضر (عشب) قريب؟
                if (!greenNear(px, W, x, y)) continue;
                int ci = (y / 4) * cw + (x / 4);
                if (white) cell[ci]++;
                if (yel) yellow[ci]++;
            }
        }
        // أفضل تجمع كرة: خلية + جيرانها، حجم صغير لا ضخم (خطوط الملعب طويلة)
        float[] ball = bestCluster(cell, cw, ch, 3, 90);
        float[] mark = bestCluster(yellow, cw, ch, 2, 60);
        markerFound = mark != null;
        if (mark != null) { markerX = mark[0]; markerY = mark[1]; }

        if (ball == null) {
            ballFound = false;
            missStreak++;
            if (missStreak > 6) {
                Engine.autoReleaseAll();
                lastDecision = "مش شايف الكرة — واقف مكاني";
            }
            return;
        }
        missStreak = 0;
        ballFound = true;
        ballX = ball[0]; ballY = ball[1];
        decide(ctx);
    }

    private static boolean greenNear(int[] px, int W, int x, int y) {
        int[][] offs = {{3, 0}, {-3, 0}, {0, 3}, {0, -3}, {3, 3}, {-3, -3}};
        for (int[] o : offs) {
            int p = px[(y + o[1]) * W + (x + o[0])];
            int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
            if (g > r + 18 && g > b + 10 && g > 60) return true;
        }
        return false;
    }

    /** مركز ثقل أقوى تجمع ضمن حدود حجم، أو null. الإحداثيات نسبية. */
    private static float[] bestCluster(int[] cell, int cw, int ch, int min, int max) {
        int best = 0, bx = -1, by = -1;
        for (int y = 0; y < ch; y++) {
            for (int x = 0; x < cw; x++) {
                int sum = 0;
                for (int dy = -1; dy <= 1; dy++)
                    for (int dx = -1; dx <= 1; dx++) {
                        int xx = x + dx, yy = y + dy;
                        if (xx >= 0 && yy >= 0 && xx < cw && yy < ch)
                            sum += cell[yy * cw + xx];
                    }
                if (sum > best) { best = sum; bx = x; by = y; }
            }
        }
        if (bx < 0 || best < min || best > max) return null;
        float sx = 0, sy = 0, sw = 0;
        for (int dy = -1; dy <= 1; dy++)
            for (int dx = -1; dx <= 1; dx++) {
                int xx = bx + dx, yy = by + dy;
                if (xx < 0 || yy < 0 || xx >= cw || yy >= ch) continue;
                int w = cell[yy * cw + xx];
                sx += (xx + 0.5f) * w; sy += (yy + 0.5f) * w; sw += w;
            }
        if (sw == 0) return null;
        return new float[]{(sx / sw) / cw, (sy / sw) / ch};
    }

    // ---------- القرار ----------
    private static void decide(Context ctx) {
        long now = System.currentTimeMillis();
        boolean right = attackRight(ctx);
        float attackX = right ? 1f : 0f;
        // تقدم الكرة ناحية مرمى الخصم 0..1
        float prog = right ? ballX : 1f - ballX;
        float ballVel = 0f;
        if (prevBallX >= 0 && now > prevBallAt) {
            float v = (ballX - prevBallX) * 1000f / (now - prevBallAt);
            ballVel = right ? v : -v;
        }
        prevBallX = ballX; prevBallAt = now;

        // قريب من مؤشر اللاعب = غالبًا معانا الكرة
        boolean nearMarker = markerFound
                && Math.hypot(ballX - markerX, (ballY - markerY) * 1.6f) < 0.09f;
        boolean likelyOurs = nearMarker || ballVel > 0.05f;

        float tx, ty;
        if (likelyOurs) {
            // اجري ناحية مرمى الخصم مع ميل لوسط الملعب
            tx = attackX;
            ty = 0.5f;
            lastDecision = "الكرة معانا — بجري لقدام";
        } else {
            // اجري ناحية الكرة نفسها (ضغط/استخلاص)
            tx = ballX;
            ty = ballY;
            lastDecision = "بضغط ناحية الكرة";
        }
        float dx = tx - (markerFound ? markerX : 0.5f);
        float dy = ty - (markerFound ? markerY : 0.62f);
        float mag = (float) Math.hypot(dx, dy);
        if (mag > 0.02f) Engine.autoStick(dx / mag, dy / mag);
        else Engine.autoStick(0f, 0f);

        // تسديد في الثلث الأخير
        if (likelyOurs && prog > 0.68f && now - lastShootAt > 2600) {
            lastShootAt = now;
            Engine.autoHold(Buttons.SHOOT, 420);
            lastDecision = "بشوط □";
            return;
        }
        // تمرير دوري واحنا متقدمين
        if (likelyOurs && prog > 0.30f && prog <= 0.68f && now - lastPassAt > 2400) {
            lastPassAt = now;
            Engine.autoTap(Buttons.PASS);
            lastDecision = "بمرر X";
            return;
        }
        // ضغط دفاعي لما الكرة في نصنا وراجعة علينا
        if (!likelyOurs && prog < 0.45f && now - lastPressAt > 1300) {
            lastPressAt = now;
            Engine.autoTap(Buttons.PASS);
            lastDecision = "ضغط دفاعي X";
        }
    }

    public static String statusLine() {
        if (!running) return "الطيار الآلي واقف";
        StringBuilder s = new StringBuilder();
        s.append(ballFound ? "الكرة ✓" : "الكرة ✗");
        if (ballFound)
            s.append(String.format(java.util.Locale.US, " (%.0f%%,%.0f%%)",
                    ballX * 100, ballY * 100));
        s.append(markerFound ? " • المؤشر ✓" : " • المؤشر ✗");
        s.append(String.format(java.util.Locale.US, " • %.1f لقطة/ث", fps));
        s.append("\n").append(lastDecision);
        if (!lastError.isEmpty()) s.append("\n⚠ ").append(lastError);
        return s.toString();
    }
}
