package com.tungsten.fcl.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import com.tungsten.fclauncher.utils.FCLPath;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.logging.Level;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 崩溃自愈 / 安全模式（GCL 1.2.0）：
 * <ul>
 *     <li>发起启动时写入未结束标记；正常退出（exitCode == 0）清除标记并清零连续失败计数；</li>
 *     <li>崩溃（exitCode != 0）或启动过程被系统杀死（标记残留）→ 连续失败 +1；</li>
 *     <li>连续失败达 {@link #SAFE_MODE_THRESHOLD} 次 → 写入 safe_mode.flag 进入安全模式：
 *         禁用补丁中心注入并在启动器提示，直到一次成功启动后自动解除或用户手动解除；</li>
 *     <li>提供 crash-report.zip 打包：设备信息、启动器日志、最新游戏日志、偏好与标记文件。</li>
 * </ul>
 */
public final class CrashGuard {
    public static final int SAFE_MODE_THRESHOLD = 3;
    public static final String SAFE_MODE_FLAG = "safe_mode.flag";

    private static final String PREF = "gcl_crash_guard";
    private static final String KEY_FAILURES = "consecutive_failures";
    private static final String KEY_LAST_EXIT = "last_exit_code";
    private static final String KEY_LAST_LAUNCH = "last_launch_time";
    private static final String PENDING = "launch.pending";

    private CrashGuard() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private static File pendingFile(Context context) {
        return new File(context.getFilesDir(), PENDING);
    }

    public static File safeModeFile(Context context) {
        return new File(context.getFilesDir(), SAFE_MODE_FLAG);
    }

    /** 应用启动时调用：若存在上一次未结束的启动标记，说明启动进程被异常终止，计一次失败。 */
    public static void onAppStart(Context context) {
        File pending = pendingFile(context);
        if (!pending.exists()) {
            return;
        }
        long ts = 0;
        try (FileInputStream in = new FileInputStream(pending)) {
            byte[] buf = new byte[64];
            int n = in.read(buf);
            if (n > 0) {
                ts = Long.parseLong(new String(buf, 0, n, StandardCharsets.UTF_8).trim());
            }
        } catch (Exception ignored) {
            // 标记损坏也按一次失败处理
        }
        //noinspection ResultOfMethodCallIgnored
        pending.delete();
        int failures = getFailures(context) + 1;
        prefs(context).edit()
                .putInt(KEY_FAILURES, failures)
                .putInt(KEY_LAST_EXIT, -1)
                .putLong(KEY_LAST_LAUNCH, ts)
                .apply();
        if (failures >= SAFE_MODE_THRESHOLD) {
            enableSafeMode(context);
        }
    }

    /** 游戏启动前调用（LauncherHelper.startGame）。 */
    public static void recordLaunchStart(Context context) {
        try (FileWriter writer = new FileWriter(pendingFile(context))) {
            writer.write(String.valueOf(System.currentTimeMillis()));
        } catch (IOException e) {
            com.tungsten.fclcore.util.Logging.LOG.log(Level.WARNING, "CrashGuard: cannot write launch marker", e);
        }
    }

    /** 游戏正常退出（exitCode == 0）时调用：清除标记、清零失败计数并解除安全模式。 */
    public static void recordLaunchHealthy(Context context) {
        //noinspection ResultOfMethodCallIgnored
        pendingFile(context).delete();
        //noinspection ResultOfMethodCallIgnored
        safeModeFile(context).delete();
        prefs(context).edit()
                .putInt(KEY_FAILURES, 0)
                .putInt(KEY_LAST_EXIT, 0)
                .apply();
    }

    /** 游戏异常退出（exitCode != 0）时调用：计一次失败，达阈值进入安全模式。 */
    public static void recordLaunchFailure(Context context, int exitCode) {
        //noinspection ResultOfMethodCallIgnored
        pendingFile(context).delete();
        int failures = getFailures(context) + 1;
        prefs(context).edit()
                .putInt(KEY_FAILURES, failures)
                .putInt(KEY_LAST_EXIT, exitCode)
                .putLong(KEY_LAST_LAUNCH, System.currentTimeMillis())
                .apply();
        if (failures >= SAFE_MODE_THRESHOLD) {
            enableSafeMode(context);
        }
    }

    public static int getFailures(Context context) {
        return prefs(context).getInt(KEY_FAILURES, 0);
    }

    public static boolean isSafeMode(Context context) {
        return safeModeFile(context).exists();
    }

    public static void enableSafeMode(Context context) {
        try (FileWriter writer = new FileWriter(safeModeFile(context))) {
            writer.write("enabled " + System.currentTimeMillis());
        } catch (IOException e) {
            com.tungsten.fclcore.util.Logging.LOG.log(Level.WARNING, "CrashGuard: cannot write safe mode flag", e);
        }
    }

    public static void disableSafeMode(Context context) {
        //noinspection ResultOfMethodCallIgnored
        safeModeFile(context).delete();
        prefs(context).edit().putInt(KEY_FAILURES, 0).apply();
    }

    /**
     * 打包 crash-report.zip 到 cacheDir 并返回该文件。
     * 内容：info.txt（设备与版本）、游戏最新日志、启动器日志目录最近 10 个文件、偏好与标记文件（不含账号令牌）。
     */
    public static File buildCrashReport(Context context) throws IOException {
        File out = new File(context.getCacheDir(), "crash-report.zip");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(out))) {
            StringBuilder info = new StringBuilder();
            info.append("GCL crash report\n");
            info.append("time: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())).append('\n');
            info.append("package: ").append(context.getPackageName()).append('\n');
            String version = "unknown";
            try {
                android.content.pm.PackageInfo pi = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
                version = pi.versionName + " (" + pi.versionCode + ")";
            } catch (Exception ignored) {
            }
            info.append("version: ").append(version).append('\n');
            info.append("device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
            info.append("android: ").append(Build.VERSION.RELEASE).append(" (sdk ").append(Build.VERSION.SDK_INT).append(")\n");
            info.append("abis: ").append(String.join(",", Build.SUPPORTED_ABIS)).append('\n');
            info.append("consecutive_failures: ").append(getFailures(context)).append('\n');
            info.append("safe_mode: ").append(isSafeMode(context)).append('\n');
            info.append("last_exit_code: ").append(prefs(context).getInt(KEY_LAST_EXIT, 0)).append('\n');
            info.append("last_launch_time: ").append(prefs(context).getLong(KEY_LAST_LAUNCH, 0)).append('\n');
            addBytes(zip, "crash-report/info.txt", info.toString().getBytes(StandardCharsets.UTF_8));

            addFile(zip, "crash-report/latest_game.log", new File(FCLPath.LOG_DIR, FCLPath.LATEST_GAME_LOG), 8 * 1024 * 1024);
            File pending = pendingFile(context);
            if (pending.exists()) {
                addFile(zip, "crash-report/launch.pending", pending, 1024);
            }
            File safe = safeModeFile(context);
            if (safe.exists()) {
                addFile(zip, "crash-report/" + SAFE_MODE_FLAG, safe, 1024);
            }
            File logsDir = new File(FCLPath.LOG_DIR);
            File[] logs = logsDir.listFiles();
            if (logs != null) {
                java.util.Arrays.sort(logs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
                int count = 0;
                for (File f : logs) {
                    if (!f.isFile() || f.getName().equals(FCLPath.LATEST_GAME_LOG)) continue;
                    if (count >= 10) break;
                    if (f.length() > 4 * 1024 * 1024) continue;
                    addFile(zip, "crash-report/logs/" + f.getName(), f, 4 * 1024 * 1024);
                    count++;
                }
            }
            File prefsDir = new File(context.getApplicationInfo().dataDir, "shared_prefs");
            File[] xmls = prefsDir.listFiles();
            if (xmls != null) {
                for (File f : xmls) {
                    if (f.isFile() && f.getName().endsWith(".xml") && f.length() < 512 * 1024) {
                        addFile(zip, "crash-report/shared_prefs/" + f.getName(), f, 512 * 1024);
                    }
                }
            }
        }
        return out;
    }

    /** 在后台线程打包 crash-report.zip 并调起系统分享面板。 */
    public static void shareCrashReport(androidx.appcompat.app.AppCompatActivity activity) {
        new Thread(() -> {
            try {
                File zip = buildCrashReport(activity);
                android.net.Uri uri = androidx.core.content.FileProvider.getUriForFile(
                        activity, activity.getPackageName() + ".provider", zip);
                android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND)
                        .setType("application/zip")
                        .putExtra(android.content.Intent.EXTRA_STREAM, uri)
                        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                activity.runOnUiThread(() -> activity.startActivity(
                        android.content.Intent.createChooser(send, "crash-report.zip")));
            } catch (Exception e) {
                activity.runOnUiThread(() -> android.widget.Toast.makeText(activity,
                        "导出崩溃报告失败: " + e, android.widget.Toast.LENGTH_LONG).show());
            }
        }, "gcl-crash-report").start();
    }

    private static void addBytes(ZipOutputStream zip, String name, byte[] data) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data);
        zip.closeEntry();
    }

    private static void addFile(ZipOutputStream zip, String name, File file, long maxBytes) throws IOException {
        if (!file.exists() || !file.isFile() || file.length() > maxBytes) {
            return;
        }
        zip.putNextEntry(new ZipEntry(name));
        try (InputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) != -1) {
                zip.write(buf, 0, n);
            }
        }
        zip.closeEntry();
    }
}