package com.ahmed.izmilipad;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * فحص تحديث ذاتي من GitHub Releases — الاستخدام الوحيد للإنترنت في التطبيق.
 * عند فتح التطبيق: طلب GET واحد لأحدث إصدار، ولو أحدث من النسخة الحالية
 * يظهر حوار عربي، وزر «تحديث» ينزّل الـAPK بـDownloadManager ثم يفتح المثبّت.
 * أي فشل (لا شبكة/لا إصدار بعد) صامت تمامًا. بدون مكتبات خارجية.
 */
public final class UpdateChecker {
    private static final String LATEST_URL =
            "https://api.github.com/repos/ahmed15500/IzmiliPad/releases/latest";
    private static final String ALLOWED_DOWNLOAD_PREFIX =
            "https://github.com/ahmed15500/IzmiliPad/";
    private static final String PREFS = "izmilipad_update";
    private static final String KEY_LAST_CHECK = "last_check_ms";
    private static final String KEY_DISMISSED_TAG = "dismissed_tag";
    // فحص تلقائي عند كل فتح/رجوع للتطبيق، بحد أقصى مرة كل 6 ساعات
    // (العملية بتفضل عايشة بسبب الخدمات، فـonCreate لوحده مش كفاية)
    private static final long AUTO_CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000;
    private static volatile boolean checking = false;

    private UpdateChecker() {}

    /** فحص تلقائي صامت عند فتح التطبيق أو الرجوع له. */
    public static void check(Activity activity) {
        long last = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_LAST_CHECK, 0);
        if (System.currentTimeMillis() - last < AUTO_CHECK_INTERVAL_MS) return;
        runCheck(activity, false);
    }

    /** فحص يدوي بزر «البحث عن آخر تحديث»: دايمًا يشتغل ويدي نتيجة. */
    public static void checkManual(Activity activity) {
        Toast.makeText(activity, "بدوّر على تحديث…", Toast.LENGTH_SHORT).show();
        runCheck(activity, true);
    }

    private static void runCheck(Activity activity, boolean manual) {
        if (checking) return;
        checking = true;
        new Thread(() -> {
            try {
                JSONObject release = fetchLatestRelease();
                activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                        .putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply();
                if (release == null) {
                    if (manual) toast(activity, "مش قادر أوصل لـGitHub — اتأكد من النت وجرّب تاني");
                    return;
                }
                String tag = release.optString("tag_name", "");
                long remoteCode = parseVersionCode(tag);
                long currentCode = currentVersionCode(activity);
                if (remoteCode <= currentCode) {
                    if (manual) toast(activity,
                            "إنت على أحدث نسخة ✓ (v" + currentCode + ")");
                    return;
                }
                String apkUrl = findApkUrl(release, remoteCode);
                if (apkUrl == null) {
                    if (manual) toast(activity, "في إصدار أحدث بس ملف التثبيت مش موجود فيه");
                    return;
                }
                String dismissed = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .getString(KEY_DISMISSED_TAG, "");
                if (!manual && tag.equals(dismissed)) return;
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    showUpdateDialog(activity, tag, apkUrl);
                });
            } catch (Exception e) {
                if (manual) toast(activity, "فحص التحديث فشل — اتأكد من النت وجرّب تاني");
                // تلقائي: صامت تمامًا — التطبيق يكمل عادي
            } finally {
                checking = false;
            }
        }, "izmilipad-update-check").start();
    }

    private static void toast(Activity activity, String msg) {
        activity.runOnUiThread(() -> {
            if (!activity.isFinishing() && !activity.isDestroyed())
                Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
        });
    }

    private static JSONObject fetchLatestRelease() throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(LATEST_URL).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("User-Agent", "IzmiliPad");
        try {
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) sb.append(line);
            }
            return new JSONObject(sb.toString());
        } finally {
            conn.disconnect();
        }
    }

    /** tag مثل v9 ← الرقم بعد v يقارن بـversionCode (الوسم = v<versionCode>) */
    static long parseVersionCode(String tag) {
        if (tag == null) return -1;
        String t = tag.trim();
        if (t.startsWith("v") || t.startsWith("V")) t = t.substring(1);
        int end = 0;
        while (end < t.length() && Character.isDigit(t.charAt(end))) end++;
        if (end == 0) return -1;
        try {
            return Long.parseLong(t.substring(0, end));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static long currentVersionCode(Context ctx) throws Exception {
        if (Build.VERSION.SDK_INT >= 28) {
            return ctx.getPackageManager()
                    .getPackageInfo(ctx.getPackageName(), 0).getLongVersionCode();
        }
        return ctx.getPackageManager()
                .getPackageInfo(ctx.getPackageName(), 0).versionCode;
    }

    private static String findApkUrl(JSONObject release, long remoteCode) {
        JSONArray assets = release.optJSONArray("assets");
        if (assets == null) return null;
        String preferred = "IzmiliPad-v" + remoteCode + ".apk";
        String fallback = null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset == null) continue;
            String name = asset.optString("name", "");
            String url = asset.optString("browser_download_url", "");
            if (!name.toLowerCase().endsWith(".apk")
                    || !url.startsWith(ALLOWED_DOWNLOAD_PREFIX)) continue;
            if (name.equalsIgnoreCase(preferred)) return url;
            if (fallback == null) fallback = url;
        }
        return fallback;
    }

    private static void showUpdateDialog(Activity activity, String tag, String apkUrl) {
        new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("تحديث جديد متاح 🎮")
                .setMessage("في نسخة أحدث من IzmiliPad (" + tag + "). "
                        + "اضغط «تحديث» لتنزيلها وتثبيتها فوق النسخة الحالية — "
                        + "إعداداتك وبروفايلاتك هتفضل زي ما هي.")
                .setPositiveButton("تحديث", (d, which) -> startDownload(activity, tag, apkUrl))
                .setNegativeButton("لاحقًا", (d, which) ->
                        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                                .putString(KEY_DISMISSED_TAG, tag).apply())
                .show();
    }

    private static void startDownload(Activity activity, String tag, String apkUrl) {
        // التثبيت من خارج المتجر يحتاج سماحًا مرة واحدة من إعدادات النظام
        if (Build.VERSION.SDK_INT >= 26
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(activity,
                    "اسمح لـIzmiliPad بتثبيت التطبيقات، وبعدين افتحه واضغط «تحديث» تاني",
                    Toast.LENGTH_LONG).show();
            activity.startActivity(new Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName())));
            return;
        }

        String fileName = "IzmiliPad-" + tag.replaceAll("[^A-Za-z0-9._-]", "") + ".apk";
        File dir = activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (dir != null) {
            File old = new File(dir, fileName);
            if (old.exists()) old.delete();
        }

        DownloadManager dm = (DownloadManager)
                activity.getSystemService(Context.DOWNLOAD_SERVICE);
        if (dm == null) return;
        DownloadManager.Request request = new DownloadManager.Request(Uri.parse(apkUrl));
        request.setTitle("IzmiliPad " + tag);
        request.setDescription("تنزيل تحديث IzmiliPad");
        request.setMimeType("application/vnd.android.package-archive");
        request.setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        request.setDestinationInExternalFilesDir(
                activity, Environment.DIRECTORY_DOWNLOADS, fileName);
        long downloadId = dm.enqueue(request);
        Toast.makeText(activity, "بيتنزّل التحديث… هيفتح المثبّت لما يخلص",
                Toast.LENGTH_LONG).show();
        registerInstallReceiver(activity, dm, downloadId);
    }

    private static void registerInstallReceiver(Activity activity,
                                                DownloadManager dm, long downloadId) {
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                if (id != downloadId) return;
                try {
                    context.unregisterReceiver(this);
                } catch (Exception ignored) {}
                if (!downloadSucceeded(dm, downloadId)) {
                    Toast.makeText(context, "تنزيل التحديث فشل — جرّب تاني",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                // URI من DownloadManager نفسه: لا حاجة لـFileProvider
                Uri apkUri = dm.getUriForDownloadedFile(downloadId);
                if (apkUri == null) return;
                Intent install = new Intent(Intent.ACTION_VIEW);
                install.setDataAndType(apkUri,
                        "application/vnd.android.package-archive");
                install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(install);
            }
        };
        IntentFilter filter =
                new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        Context app = activity.getApplicationContext();
        if (Build.VERSION.SDK_INT >= 33) {
            app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            app.registerReceiver(receiver, filter);
        }
    }

    private static boolean downloadSucceeded(DownloadManager dm, long downloadId) {
        try (Cursor c = dm.query(
                new DownloadManager.Query().setFilterById(downloadId))) {
            if (c != null && c.moveToFirst()) {
                int status = c.getInt(
                        c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                return status == DownloadManager.STATUS_SUCCESSFUL;
            }
        } catch (Exception ignored) {}
        return false;
    }
}
