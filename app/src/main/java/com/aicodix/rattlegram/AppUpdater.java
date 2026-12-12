package com.aicodix.rattlegram;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.appcompat.app.AlertDialog;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AppUpdater {
    private static final String API = "https://api.github.com/repos/szotsy/Orfeusz-Rattlegram/releases/latest";
    private static final String PREFS = "orfeusz_update_state";
    private static final String PENDING_VERSION = "pending_version";
    private static final String LAST_AUTO_CHECK = "last_auto_check";
    private static final long AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private AppUpdater() { }

    public static void cleanupAfterSuccessfulInstall(Context context) {
        android.content.SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String pending = prefs.getString(PENDING_VERSION, null);
        if (pending == null) return;
        String installed = installedVersion(context);
        if (compareVersions(installed, pending) >= 0) {
            File apk = new File(context.getFilesDir(), "updates/orfeusz-update.apk");
            if (apk.exists()) apk.delete();
            prefs.edit().remove(PENDING_VERSION).apply();
        }
    }

    public static void checkAutomaticallyIfDue(Activity activity) {
        android.content.SharedPreferences prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long lastCheck = prefs.getLong(LAST_AUTO_CHECK, 0L);
        long now = System.currentTimeMillis();
        if (now - lastCheck < AUTO_CHECK_INTERVAL_MS) return;
        prefs.edit().putLong(LAST_AUTO_CHECK, now).apply();
        check(activity, true);
    }

    public static void check(Activity activity) { check(activity, false); }

    private static void check(Activity activity, boolean automatic) {
        if (!automatic) Toast.makeText(activity, R.string.update_checking, Toast.LENGTH_SHORT).show();
        EXECUTOR.execute(() -> {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(API).openConnection();
                connection.setRequestMethod("GET");
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                connection.setRequestProperty("User-Agent", "Orfeusz-Rattlegram-Android");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(20000);
                int status = connection.getResponseCode();
                if (status != HttpURLConnection.HTTP_OK) throw new Exception("HTTP " + status);
                StringBuilder jsonText = new StringBuilder();
                try (InputStream input = connection.getInputStream()) {
                    byte[] buffer = new byte[4096];
                    int count;
                    while ((count = input.read(buffer)) != -1) jsonText.append(new String(buffer, 0, count, "UTF-8"));
                }
                JSONObject release = new JSONObject(jsonText.toString());
                String tag = release.optString("tag_name", "").trim();
                String version = tag.startsWith("v") ? tag.substring(1) : tag;
                JSONArray assets = release.optJSONArray("assets");
                String downloadUrl = null;
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.getJSONObject(i);
                        String name = asset.optString("name", "");
                        if (name.toLowerCase(java.util.Locale.ROOT).endsWith(".apk")) {
                            downloadUrl = asset.optString("browser_download_url", null);
                            if (downloadUrl != null) break;
                        }
                    }
                }
                if (version.isEmpty()) throw new Exception("Missing release version");
                if (compareVersions(version, installedVersion(activity)) <= 0) {
                    if (!automatic) activity.runOnUiThread(() -> Toast.makeText(activity, R.string.update_latest, Toast.LENGTH_LONG).show());
                    return;
                }
                if (downloadUrl == null) {
                    activity.runOnUiThread(() -> Toast.makeText(activity, R.string.update_no_apk, Toast.LENGTH_LONG).show());
                    return;
                }
                String finalDownloadUrl = downloadUrl;
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && activity.isDestroyed())) return;
                    new AlertDialog.Builder(activity, R.style.Theme_AlertDialog)
                        .setTitle(R.string.check_updates)
                        .setMessage(activity.getString(R.string.update_available, version))
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.update_install, (dialog, which) -> downloadAndInstall(activity, version, finalDownloadUrl))
                        .show();
                });
            } catch (Exception error) {
                String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
                if (!automatic) activity.runOnUiThread(() -> Toast.makeText(activity,
                        activity.getString(R.string.update_download_failed, message), Toast.LENGTH_LONG).show());
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private static void downloadAndInstall(Activity activity, String version, String downloadUrl) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(activity, R.string.update_install_permission, Toast.LENGTH_LONG).show();
            Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(settings);
            return;
        }
        EXECUTOR.execute(() -> {
            HttpURLConnection connection = null;
            File apk = new File(activity.getFilesDir(), "updates/orfeusz-update.apk");
            try {
                File directory = apk.getParentFile();
                if (directory == null || (!directory.exists() && !directory.mkdirs())) throw new Exception("Cannot create update folder");
                if (apk.exists() && !apk.delete()) throw new Exception("Cannot replace previous APK");
                connection = (HttpURLConnection) new URL(downloadUrl).openConnection();
                connection.setRequestProperty("User-Agent", "Orfeusz-Rattlegram-Android");
                connection.setConnectTimeout(20000);
                connection.setReadTimeout(30000);
                if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) throw new Exception("APK download failed");
                try (InputStream input = new BufferedInputStream(connection.getInputStream());
                     FileOutputStream output = new FileOutputStream(apk)) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                    output.flush();
                }
                if (apk.length() < 100000) throw new Exception("Invalid APK file");
                activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                        .putString(PENDING_VERSION, version).apply();
                Uri uri = FileProvider.getUriForFile(activity,
                        activity.getPackageName() + ".fileprovider", apk);
                Intent install = new Intent(Intent.ACTION_VIEW);
                install.setDataAndType(uri, "application/vnd.android.package-archive");
                install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                activity.runOnUiThread(() -> {
                    try {
                        activity.startActivity(install);
                    } catch (Exception error) {
                        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(PENDING_VERSION).apply();
                        Toast.makeText(activity, R.string.update_install_permission, Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception error) {
                if (apk.exists()) apk.delete();
                String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
                activity.runOnUiThread(() -> Toast.makeText(activity,
                        activity.getString(R.string.update_download_failed, message), Toast.LENGTH_LONG).show());
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private static String installedVersion(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info.versionName == null ? "0" : info.versionName;
        } catch (Exception ignored) {
            return "0";
        }
    }

    private static int compareVersions(String first, String second) {
        String[] a = first.replaceFirst("^[vV]", "").split("[.-]");
        String[] b = second.replaceFirst("^[vV]", "").split("[.-]");
        int length = Math.max(a.length, b.length);
        for (int i = 0; i < length; i++) {
            int x = i < a.length ? numericPrefix(a[i]) : 0;
            int y = i < b.length ? numericPrefix(b[i]) : 0;
            if (x != y) return Integer.compare(x, y);
        }
        return 0;
    }

    private static int numericPrefix(String value) {
        int end = 0;
        while (end < value.length() && Character.isDigit(value.charAt(end))) end++;
        try { return end == 0 ? 0 : Integer.parseInt(value.substring(0, end)); }
        catch (NumberFormatException ignored) { return 0; }
    }
}
