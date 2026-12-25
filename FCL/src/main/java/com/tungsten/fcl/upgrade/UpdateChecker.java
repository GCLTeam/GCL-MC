package com.tungsten.fcl.upgrade;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.widget.Toast;

import com.google.gson.reflect.TypeToken;
import com.mio.promo.QuarkPromo;
import com.tungsten.fcl.R;
import com.tungsten.fclcore.task.Schedulers;
import com.tungsten.fclcore.task.Task;
import com.tungsten.fclcore.util.gson.JsonUtils;
import com.tungsten.fclcore.util.io.NetworkUtils;
import com.tungsten.fcllibrary.util.LocaleUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicBoolean;

public class UpdateChecker {

    public static final String UPDATE_CHECK_URL = "https://api.github.com/repos/GCLTeam/GCL-MC/releases/latest";
    public static final String UPDATE_CHECK_URL_CN = "https://api.github.com/repos/GCLTeam/GCL-MC/releases/latest";

    private static UpdateChecker instance;

    public static UpdateChecker getInstance() {
        if (instance == null) {
            instance = new UpdateChecker();
        }
        return instance;
    }

    /** 检查更新进行中：同步 CAS 置位，快速连点在异步任务起跑前即被忽略 */
    private final AtomicBoolean checking = new AtomicBoolean(false);

    /** 拉取当前版本更新内容进行中：同上防抖 */
    private final AtomicBoolean changelogLoading = new AtomicBoolean(false);

    public boolean isChecking() {
        return checking.get();
    }

    public UpdateChecker() {

    }

    public Task<?> checkManually(Context context) {
        return check(context, true, true);
    }

    /**
     * 拉取版本表并弹出当前版本的更新内容（设置页"查看更新内容"入口）。
     * 版本表中没有当前版本条目（官方下架或自定义构建）时给出提示。
     */
    /**
     * GCL 1.7.5：旧的 FCL version_map 更新源已移除，这里改为打开 GCL 自己的发布页查看更新内容。
     */
    public Task<?> showCurrentChangelog(Context context) {
        return Task.runAsync(() -> {
            com.tungsten.fcl.gclui.GclV16.INSTANCE.openLatestRelease(context, null);
        });
    }

    public Task<?> checkAuto(Context context) {
        return check(context, false, false);
    }

    /**
     * GCL 1.7.5：不再读取 FCL 官方 version_map（它会把 GCL 用户引导去装 FCL）。
     * 手动检查交给 GCL 自己的更新检查（GitHub Releases）；静默检查由主页更新横幅负责。
     */
    public Task<?> check(Context context, boolean showBeta, boolean showAlert) {
        return Task.runAsync(() -> {
            if (showAlert) {
                com.tungsten.fcl.gclui.GclV16.INSTANCE.checkUpdateUi(context, false);
            }
        });
    }

    public static int getCurrentVersionCode(Context context) {
        PackageManager pm = context.getPackageManager();
        try {
            PackageInfo packageInfo = pm.getPackageInfo(context.getPackageName(), 0);
            return packageInfo.versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            e.printStackTrace();
            throw new IllegalStateException("Can't get current version code");
        }
    }

    private void showUpdateDialog(Context context, RemoteVersion version) {
        Schedulers.androidUIThread().execute(() -> {
            UpdateDialog dialog = new UpdateDialog(context, version);
            dialog.show();
        });
    }

    public static boolean isIgnore(Context context, int code) {
        SharedPreferences sharedPreferences = context.getSharedPreferences("launcher", Context.MODE_PRIVATE);
        return sharedPreferences.getInt("ignore_update", -1) == code;
    }

    public static void setIgnore(Context context, int code) {
        SharedPreferences sharedPreferences = context.getSharedPreferences("launcher", Context.MODE_PRIVATE);
        @SuppressLint("CommitPrefEdits") SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putInt("ignore_update", code);
        editor.apply();
    }

}
