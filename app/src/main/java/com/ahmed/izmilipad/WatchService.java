package com.ahmed.izmilipad;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.TrafficStats;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.Toast;

import java.util.List;
import java.util.Set;

/**
 * خدمة أمامية لجلسة إزميلي واتش: مؤقّت جلسة، كشف التطبيق الحالي في المقدمة
 * (UsageStats وبموافقة المستخدم من الإعدادات، وللتطبيقات المختارة فقط)،
 * مراقبة بطارية/حرارة/استهلاك نت، وزر إيقاف طارئ عائم.
 * لا تخطي إعلانات، لا تفاعل وهمي، لا التفاف على anti-bot.
 */
public class WatchService extends Service {
    public static final String ACT_START = "start";
    public static final String ACT_PAUSE = "pause";
    public static final String ACT_RESUME = "resume";
    public static final String ACT_STOP = "stop";
    private static final int NOTIF_ID = 77;
    private static final String CHANNEL = "izmiliwatch";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean running = false;
    private long dataStart = -1;
    private Button stopButton;
    private ConnectivityManager.NetworkCallback netCallback;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            if ("running".equals(WatchStore.sessionState(WatchService.this))) {
                WatchStore.setSessionSeconds(WatchService.this,
                        WatchStore.sessionSeconds(WatchService.this) + 5);
                WatchStore.addTotalSeconds(WatchService.this, 5);
                updateCurrentApp();
                updateDataUsage();
                checkTarget();
            }
            handler.postDelayed(this, 5000);
        }
    };

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String act = intent != null ? intent.getAction() : null;
        if (ACT_STOP.equals(act)) { stopSession(); return START_NOT_STICKY; }
        if (ACT_PAUSE.equals(act)) {
            WatchStore.setSessionState(this, "paused");
            WatchStore.setStatusLine(this, "الجلسة متوقفة مؤقتًا ⏸");
            startForeground(NOTIF_ID, buildNotification());
            return START_STICKY;
        }
        // start / resume
        WatchStore.setSessionState(this, "running");
        WatchStore.setStatusLine(this, "الجلسة شغالة ▶");
        if (ACT_START.equals(act)) {
            WatchStore.resetAutomationActions(this);
            WatchStore.setAutoPaused(this, false);
            WatchStore.log(this, "▶ بدأت جلسة مشاهدة — الأتمتة "
                    + (WatchStore.autoNext(this) ? "شغالة" : "مقفولة"));
            WatchStore.setSessionSeconds(this, 0);
            dataStart = TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes();
            WatchStore.setDataBytesSession(this, 0);
        }
        startForeground(NOTIF_ID, buildNotification());
        if (!running) {
            running = true;
            handler.post(tick);
            showFloatingStop();
            watchConnectivity();
        }
        return START_STICKY;
    }

    private void stopSession() {
        // إيقاف فوري: الجلسة واقفة = خدمة الكشف ممنوعة من أي ضغط تلقائي
        WatchStore.setAutoPaused(this, false);
        WatchStore.log(this, "⏹ الجلسة وقفت — الأتمتة وقفت فورًا");
        WatchStore.setSessionState(this, "stopped");
        WatchStore.setStatusLine(this, "الجلسة وقفت ⏹");
        running = false;
        handler.removeCallbacks(tick);
        hideFloatingStop();
        if (netCallback != null) {
            try {
                ConnectivityManager cm = (ConnectivityManager)
                        getSystemService(CONNECTIVITY_SERVICE);
                if (cm != null) cm.unregisterNetworkCallback(netCallback);
            } catch (Exception ignored) {}
            netCallback = null;
        }
        stopForeground(true);
        stopSelf();
    }

    private void checkTarget() {
        long target = WatchStore.targetMinutes(this) * 60L;
        if (WatchStore.sessionSeconds(this) >= target) {
            WatchStore.setStatusLine(this, "وصلت لهدف الجلسة 🎉 ووقفت تلقائيًا");
            Toast.makeText(this, "إزميلي واتش: خلصت هدف الجلسة 🎉",
                    Toast.LENGTH_LONG).show();
            stopSession();
        }
    }

    /** التطبيق الحالي في المقدمة — فقط لو المستخدم منح Usage Access، وللمختارة فقط. */
    private void updateCurrentApp() {
        try {
            UsageStatsManager usm = (UsageStatsManager)
                    getSystemService(USAGE_STATS_SERVICE);
            if (usm == null) return;
            long now = System.currentTimeMillis();
            List<UsageStats> stats = usm.queryUsageStats(
                    UsageStatsManager.INTERVAL_DAILY, now - 60_000, now);
            if (stats == null || stats.isEmpty()) return;
            UsageStats latest = null;
            for (UsageStats s : stats) {
                if (latest == null || s.getLastTimeUsed() > latest.getLastTimeUsed())
                    latest = s;
            }
            if (latest == null) return;
            Set<String> selected = WatchStore.selectedApps(this);
            String pkg = latest.getPackageName();
            if (selected.contains(pkg)) {
                String label = pkg;
                try {
                    label = getPackageManager()
                            .getApplicationLabel(getPackageManager()
                                    .getApplicationInfo(pkg, 0)).toString();
                } catch (Exception ignored) {}
                WatchStore.setCurrentApp(this, label);
            }
        } catch (Exception ignored) {}
    }

    private void updateDataUsage() {
        long total = TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes();
        if (dataStart >= 0 && total >= dataStart)
            WatchStore.setDataBytesSession(this, total - dataStart);
    }

    private void watchConnectivity() {
        try {
            ConnectivityManager cm = (ConnectivityManager)
                    getSystemService(CONNECTIVITY_SERVICE);
            if (cm == null) return;
            netCallback = new ConnectivityManager.NetworkCallback() {
                @Override public void onLost(Network network) {
                    WatchStore.setStatusLine(WatchService.this,
                            "النت قطع ⚠️ — الجلسة مستنية الاتصال");
                }
                @Override public void onAvailable(Network network) {
                    if ("running".equals(WatchStore.sessionState(WatchService.this)))
                        WatchStore.setStatusLine(WatchService.this,
                                "النت رجع ✓ الجلسة مكملة");
                }
            };
            cm.registerDefaultNetworkCallback(netCallback);
        } catch (Exception ignored) {}
    }

    private void showFloatingStop() {
        if (!Settings.canDrawOverlays(this) || stopButton != null) return;
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null) return;
        stopButton = new Button(this);
        stopButton.setText("⏹ إيقاف");
        stopButton.setTextColor(Color.WHITE);
        stopButton.setAllCaps(false);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#C62828"));
        bg.setCornerRadius(48f);
        stopButton.setBackground(bg);
        stopButton.setOnClickListener(v -> {
            Toast.makeText(this, "إزميلي واتش وقف ⏹", Toast.LENGTH_SHORT).show();
            stopSession();
        });
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.END;
        lp.x = 24; lp.y = 160;
        try { wm.addView(stopButton, lp); } catch (Exception e) { stopButton = null; }
    }

    private void hideFloatingStop() {
        if (stopButton == null) return;
        try {
            WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            if (wm != null) wm.removeView(stopButton);
        } catch (Exception ignored) {}
        stopButton = null;
    }

    private Notification buildNotification() {
        NotificationManager nm = (NotificationManager)
                getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,
                    "إزميلي واتش", NotificationManager.IMPORTANCE_LOW));
        }
        Intent open = new Intent(this, WatchActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(this, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, WatchService.class).setAction(ACT_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 2, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        long mins = WatchStore.sessionSeconds(this) / 60;
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        return b.setContentTitle("👁 إزميلي واتش — جلسة مشاهدة")
                .setContentText(WatchStore.currentApp(this) + " • " + mins + " دقيقة")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentIntent(openPi)
                .addAction(android.R.drawable.ic_media_pause, "إيقاف الجلسة", stopPi)
                .setOngoing(true)
                .build();
    }

    /** نسبة البطارية والحرارة الحالية للداشبورد. */
    public static String batteryLine(Context c) {
        try {
            Intent i = c.registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (i == null) return "البطارية: —";
            int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
            int pct = scale > 0 ? Math.round(level * 100f / scale) : -1;
            return "🔋 " + pct + "% • 🌡 " + (temp / 10f) + "°C";
        } catch (Exception e) {
            return "البطارية: —";
        }
    }

    @Override public void onDestroy() {
        running = false;
        handler.removeCallbacks(tick);
        hideFloatingStop();
        super.onDestroy();
    }
}
