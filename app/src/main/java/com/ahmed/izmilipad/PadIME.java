package com.ahmed.izmilipad;

import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * وضع التوافق: لوحة مفاتيح خاصة بالتطبيق تُختار أثناء اللعب.
 * لوحة المفاتيح النشطة تستقبل أحداث الدراع (أزرار وحركة عصاية عبر
 * onKeyDown/onGenericMotionEvent) حتى لو خدمة إمكانية الوصول لم تستلم
 * حركة العصاية على هذا الجهاز. الأحداث تُمرَّر لمحرك Engine، واللمسات
 * ينفّذها PadService. لا قراءة لما يُكتب ولا شبكة — اللوحة لا تكتب أصلًا.
 */
public class PadIME extends InputMethodService {

    @Override
    public void onCreate() {
        super.onCreate();
        if (Engine.ctx == null) Engine.ctx = getApplicationContext();
    }

    @Override
    public View onCreateInputView() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bar.setPadding(24, 16, 24, 16);
        TextView t = new TextView(this);
        t.setText("IzmiliPad — وضع التوافق شغال (الدراع بيتحكم في اللعبة)");
        t.setTextSize(15);
        bar.addView(t, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button sw = new Button(this);
        sw.setText("رجوع للوحة مفاتيحي");
        sw.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 28) switchToNextInputMethod(false);
        });
        bar.addView(sw);
        return bar;
    }

    @Override
    public void onWindowShown() {
        super.onWindowShown();
        Engine.imeActive = true;
        if (Engine.ctx == null) Engine.ctx = getApplicationContext();
    }

    @Override
    public void onWindowHidden() {
        Engine.imeActive = false;
        super.onWindowHidden();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (event != null && isGamepad(event)) {
            return Engine.handleKey("IME", keyCode, KeyEvent.ACTION_DOWN,
                    event.getRepeatCount())
                    || super.onKeyDown(keyCode, event);
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (event != null && isGamepad(event)) {
            return Engine.handleKey("IME", keyCode, KeyEvent.ACTION_UP, 0)
                    || super.onKeyUp(keyCode, event);
        }
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        if (event != null) {
            int src = event.getSource();
            if ((src & android.view.InputDevice.SOURCE_JOYSTICK) != 0
                    || (src & android.view.InputDevice.SOURCE_GAMEPAD) != 0) {
                Engine.handleMotion("IME",
                        event.getAxisValue(MotionEvent.AXIS_X),
                        event.getAxisValue(MotionEvent.AXIS_Y),
                        event.getAxisValue(MotionEvent.AXIS_Z),
                        event.getAxisValue(MotionEvent.AXIS_RZ),
                        Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
                                event.getAxisValue(MotionEvent.AXIS_BRAKE)),
                        Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
                                event.getAxisValue(MotionEvent.AXIS_GAS)));
                return true;
            }
        }
        return super.onGenericMotionEvent(event);
    }

    private boolean isGamepad(KeyEvent e) {
        int src = e.getSource();
        return (src & android.view.InputDevice.SOURCE_GAMEPAD) != 0
                || (src & android.view.InputDevice.SOURCE_JOYSTICK) != 0;
    }
}
