package com.ahmed.izmilipad;

import android.app.Service;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import java.util.HashMap;
import java.util.Map;

/**
 * محرر أماكن: اسحب كل دائرة فوق زرار اللعبة، واضغط ضغطة قصيرة على دائرة
 * لفتح إعدادات زرها (نوع الفعل/اتجاه ومسافة الفليك/سرعة التيربو).
 * فيه معالج معايرة سريع يرشدك زرًا زرًا.
 */
public class EditorOverlayService extends Service {
    private WindowManager wm;
    private EditorView view;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (view != null) return START_NOT_STICKY;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        view = new EditorView();
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        try {
            wm.addView(view, lp);
        } catch (Exception e) {
            Toast.makeText(this, "لازم تسمح بالظهور فوق التطبيقات أولًا", Toast.LENGTH_LONG).show();
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        if (view != null && wm != null) {
            try { wm.removeView(view); } catch (Exception ignored) {}
            view = null;
        }
        if (OverlayService.instance != null) OverlayService.instance.refreshHints();
        super.onDestroy();
    }

    private final class EditorView extends View {
        private final Map<String, float[]> pos = new HashMap<>();
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
        private String dragging = null, configuring = null;
        private float downX, downY;
        private long downAt;
        private int calibStep = -1; // -1 = لا معايرة
        private final RectF saveRect = new RectF(), closeRect = new RectF(),
                calibRect = new RectF(), panelRect = new RectF();
        private final RectF[] optRects = new RectF[6];
        private final String[] optLabels = new String[6];

        EditorView() {
            super(EditorOverlayService.this);
            for (String[] b : Buttons.ALL)
                pos.put(b[0], new float[]{Buttons.x(getContext(), b[0]),
                        Buttons.y(getContext(), b[0])});
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(4f);
            stroke.setColor(Color.WHITE);
            text.setColor(Color.WHITE);
            text.setTextAlign(Paint.Align.CENTER);
            bar.setColor(Color.argb(225, 20, 20, 28));
            for (int i = 0; i < optRects.length; i++) optRects[i] = new RectF();
        }

        private String label(String id) {
            for (String[] b : Buttons.ALL) if (b[0].equals(id)) return b[1];
            return id;
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            c.drawColor(Color.argb(90, 0, 0, 0));
            float r = Math.min(w, h) * 0.075f;
            text.setTextSize(34f);
            for (int i = 0; i < Buttons.ALL.length; i++) {
                String[] b = Buttons.ALL[i];
                float[] p = pos.get(b[0]);
                float cx = p[0] * w, cy = p[1] * h;
                boolean hot = b[0].equals(dragging) || i == calibStep
                        || b[0].equals(configuring);
                fill.setColor(hot ? Color.argb(220, 255, 140, 0)
                        : Color.argb(170, 30, 110, 200));
                c.drawCircle(cx, cy, r, fill);
                c.drawCircle(cx, cy, r, stroke);
                c.drawText(b[1], cx, cy + 12f, text);
            }
            // شريط سفلي
            float bh = 110f;
            saveRect.set(w * 0.68f, h - bh - 20, w * 0.97f, h - 20);
            calibRect.set(w * 0.36f, h - bh - 20, w * 0.65f, h - 20);
            closeRect.set(w * 0.03f, h - bh - 20, w * 0.33f, h - 20);
            for (RectF rf : new RectF[]{saveRect, calibRect, closeRect})
                c.drawRoundRect(rf, 24f, 24f, bar);
            text.setTextSize(40f);
            c.drawText("حفظ", saveRect.centerX(), saveRect.centerY() + 14f, text);
            c.drawText(calibStep >= 0 ? "التالي ⏭" : "معايرة سريعة",
                    calibRect.centerX(), calibRect.centerY() + 14f, text);
            c.drawText("إغلاق", closeRect.centerX(), closeRect.centerY() + 14f, text);

            text.setTextSize(36f);
            if (calibStep >= 0 && calibStep < Buttons.ALL.length) {
                c.drawText("معايرة " + (calibStep + 1) + "/" + Buttons.ALL.length
                        + ": حط دائرة «" + Buttons.ALL[calibStep][1]
                        + "» فوق زرارها في اللعبة ثم «التالي»", w / 2f, 64f, text);
            } else {
                c.drawText("اسحب الدوائر فوق أزرار اللعبة • ضغطة قصيرة على دائرة = إعدادات زرها",
                        w / 2f, 64f, text);
            }
            if (configuring != null) drawPanel(c, w, h);
        }

        private void drawPanel(Canvas c, int w, int h) {
            String id = configuring;
            panelRect.set(w * 0.22f, h * 0.14f, w * 0.78f, h * 0.86f);
            c.drawRoundRect(panelRect, 30f, 30f, bar);
            text.setTextSize(42f);
            c.drawText("إعدادات: " + label(id), panelRect.centerX(),
                    panelRect.top + 64f, text);
            optLabels[0] = "نوع الفعل: " + Buttons.ACT_NAMES[Buttons.action(getContext(), id)]
                    + "  (اضغط للتبديل)";
            optLabels[1] = "اتجاه الفليك: " + Buttons.DIR_NAMES[Buttons.flickDir(getContext(), id)];
            optLabels[2] = String.format(java.util.Locale.US,
                    "مسافة الفليك: %.2f  (+)", Buttons.flickDist(getContext(), id));
            optLabels[3] = "مسافة الفليك: (−)";
            optLabels[4] = "سرعة التيربو: كل " + Buttons.turboMs(getContext(), id)
                    + "ms  (اضغط للتبديل)";
            optLabels[5] = "✔ تمام، إغلاق";
            float y = panelRect.top + 110f;
            float rowH = (panelRect.height() - 140f) / 6f;
            text.setTextSize(38f);
            for (int i = 0; i < 6; i++) {
                optRects[i].set(panelRect.left + 30, y, panelRect.right - 30, y + rowH - 14);
                fill.setColor(Color.argb(200, 45, 55, 80));
                c.drawRoundRect(optRects[i], 20f, 20f, fill);
                c.drawText(optLabels[i], optRects[i].centerX(),
                        optRects[i].centerY() + 13f, text);
                y += rowH;
            }
        }

        private void panelTap(int i) {
            String id = configuring;
            switch (i) {
                case 0:
                    Buttons.setAction(getContext(), id,
                            (Buttons.action(getContext(), id) + 1) % Buttons.ACT_NAMES.length);
                    break;
                case 1:
                    Buttons.setFlickDir(getContext(), id,
                            (Buttons.flickDir(getContext(), id) + 1) % 4);
                    break;
                case 2:
                    Buttons.setFlickDist(getContext(), id,
                            Buttons.flickDist(getContext(), id) + 0.03f);
                    break;
                case 3:
                    Buttons.setFlickDist(getContext(), id,
                            Buttons.flickDist(getContext(), id) - 0.03f);
                    break;
                case 4: {
                    int[] rates = {80, 110, 140, 200, 300};
                    int cur = Buttons.turboMs(getContext(), id), next = rates[0];
                    for (int r : rates) if (r > cur) { next = r; break; }
                    Buttons.setTurboMs(getContext(), id, next);
                    break;
                }
                case 5:
                    configuring = null;
                    break;
            }
            invalidate();
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int w = getWidth(), h = getHeight();
            float x = e.getX(), y = e.getY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = x; downY = y; downAt = System.currentTimeMillis();
                    if (configuring != null) {
                        for (int i = 0; i < 6; i++)
                            if (optRects[i].contains(x, y)) { panelTap(i); return true; }
                        configuring = null;
                        invalidate();
                        return true;
                    }
                    if (saveRect.contains(x, y)) {
                        for (String[] b : Buttons.ALL) {
                            float[] p = pos.get(b[0]);
                            Buttons.save(getContext(), b[0], p[0], p[1]);
                        }
                        Toast.makeText(getContext(), "اتحفظت الأماكن والإعدادات ✓",
                                Toast.LENGTH_SHORT).show();
                        stopSelf();
                        return true;
                    }
                    if (closeRect.contains(x, y)) { stopSelf(); return true; }
                    if (calibRect.contains(x, y)) {
                        calibStep++;
                        if (calibStep >= Buttons.ALL.length) {
                            calibStep = -1;
                            Toast.makeText(getContext(),
                                    "خلصت المعايرة — اضغط حفظ", Toast.LENGTH_SHORT).show();
                        }
                        invalidate();
                        return true;
                    }
                    float r = Math.min(w, h) * 0.11f;
                    float best = Float.MAX_VALUE;
                    dragging = null;
                    for (String[] b : Buttons.ALL) {
                        float[] p = pos.get(b[0]);
                        float d = (float) Math.hypot(p[0] * w - x, p[1] * h - y);
                        if (d < r && d < best) { best = d; dragging = b[0]; }
                    }
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (dragging != null
                            && Math.hypot(x - downX, y - downY) > 18) {
                        pos.put(dragging, new float[]{
                                Buttons.clamp(x / w), Buttons.clamp(y / h)});
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    // ضغطة قصيرة بدون سحب = إعدادات الزر
                    if (dragging != null
                            && Math.hypot(x - downX, y - downY) <= 18
                            && System.currentTimeMillis() - downAt < 400
                            && !Buttons.STICK.equals(dragging)) {
                        configuring = dragging;
                    }
                    dragging = null;
                    invalidate();
                    return true;
            }
            return true;
        }
    }
}
