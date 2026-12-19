package com.ahmed.izmilipad;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.accessibilityservice.GestureDescription;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * مسار إمكانية الوصول: يلتقط أزرار/عصاية الدراع وينفّذ اللمسات (dispatchGesture).
 * لا يقرأ محتوى الشاشة (canRetrieveWindowContent=false) ولا شبكة إطلاقًا،
 * وأحداث النافذة محصورة في eFootball لمعرفة أنها في المقدمة فقط.
 */
public class PadService extends AccessibilityService implements Engine.GestureSink {
    public static volatile PadService instance;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onServiceConnected() {
        instance = this;
        Engine.ctx = getApplicationContext();
        Engine.sink = this;
        AccessibilityServiceInfo info = getServiceInfo();
        if (info != null) {
            info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
                    | AccessibilityServiceInfo.FLAG_SEND_MOTION_EVENTS;
            info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
            info.packageNames = new String[]{"jp.konami.pesam"};
            setServiceInfo(info);
        }
    }

    @Override
    public void onDestroy() {
        if (instance == this) {
            instance = null;
            Engine.sink = null;
            Engine.gameForeground = false;
            Engine.releaseAll();
        }
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // فقط اسم الحزمة — لا محتوى
        if (event != null && "jp.konami.pesam".contentEquals(event.getPackageName())) {
            Engine.gameForeground = true;
        }
    }

    @Override
    public void onInterrupt() {}

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (event == null) return false;
        return Engine.handleKey("خدمة إمكانية الوصول", event.getKeyCode(),
                event.getAction(), event.getRepeatCount());
    }

    @Override
    public void onMotionEvent(MotionEvent event) {
        if (event == null) return;
        int src = event.getSource();
        if ((src & android.view.InputDevice.SOURCE_JOYSTICK) == 0
                && (src & android.view.InputDevice.SOURCE_GAMEPAD) == 0) return;
        Engine.handleMotion("خدمة إمكانية الوصول",
                event.getAxisValue(MotionEvent.AXIS_X),
                event.getAxisValue(MotionEvent.AXIS_Y),
                event.getAxisValue(MotionEvent.AXIS_Z),
                event.getAxisValue(MotionEvent.AXIS_RZ),
                Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
                        event.getAxisValue(MotionEvent.AXIS_BRAKE)),
                Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
                        event.getAxisValue(MotionEvent.AXIS_GAS)));
    }

    @Override
    public boolean dispatch(GestureDescription g, final Engine.GestureResult cb) {
        return dispatchGesture(g, cb == null ? null : new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription d) { cb.completed(); }
            @Override public void onCancelled(GestureDescription d) { cb.cancelled(); }
        }, handler);
    }
}
