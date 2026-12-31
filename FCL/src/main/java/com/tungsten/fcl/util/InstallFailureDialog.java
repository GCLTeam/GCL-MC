package com.tungsten.fcl.util;

import android.content.Context;

import com.mio.util.AndroidUtilKt;
import com.tungsten.fcl.R;
import com.tungsten.fclcore.download.ArtifactMalformedException;
import com.tungsten.fclcore.download.DefaultDependencyManager;
import com.tungsten.fclcore.download.UnsupportedInstallationException;
import com.tungsten.fclcore.download.VersionMismatchException;
import com.tungsten.fclcore.download.game.GameAssetIndexDownloadTask;
import com.tungsten.fclcore.download.game.LibraryDownloadException;
import com.tungsten.fclcore.task.DownloadException;
import com.tungsten.fclcore.util.StringUtils;
import com.tungsten.fclcore.util.io.ResponseCodeException;
import com.tungsten.fcllibrary.component.dialog.FCLAlertDialog;

import java.net.SocketTimeoutException;
import java.net.URL;
import java.util.concurrent.CancellationException;
import java.util.zip.ZipException;

/** 安装失败的统一报错弹窗（原 VersionInstallInfoPage.alertFailureMessage，旧下载页清理时移到此处） */
public final class InstallFailureDialog {
    private InstallFailureDialog() {
    }

    public static void alertFailureMessage(Context context, Exception exception, Runnable next) {
        FCLAlertDialog.Builder builder = new FCLAlertDialog.Builder(context);
        builder.setCancelable(false);
        builder.setAlertLevel(FCLAlertDialog.AlertLevel.ALERT);
        builder.setNegativeButton(context.getString(com.tungsten.fcl.R.string.dialog_positive), next::run);
        String title;
        String msg;
        if (exception instanceof LibraryDownloadException) {
            String message = context.getString(R.string.launch_failed_download_library, ((LibraryDownloadException) exception).getLibrary().getName()) + "\n";
            if (exception.getCause() instanceof ResponseCodeException rce) {
                int responseCode = rce.getResponseCode();
                URL url = rce.getUrl();
                if (responseCode == 404)
                    message += context.getString(R.string.download_code_404, url);
                else
                    message += context.getString(R.string.download_failed, url, responseCode);
            } else {
                message += StringUtils.getStackTrace(exception.getCause());
            }
            title = context.getString(R.string.install_failed_downloading);
            msg = message;
        } else if (exception instanceof DownloadException) {
            URL url = ((DownloadException) exception).getUrl();
            if (exception.getCause() instanceof SocketTimeoutException) {
                title = context.getString(R.string.install_failed_downloading);
                msg = context.getString(R.string.install_failed_downloading_timeout, url);
            } else if (exception.getCause() instanceof ResponseCodeException responseCodeException) {
                if (AndroidUtilKt.hasStringId(context, "download_code_" + responseCodeException.getResponseCode())) {
                    title = context.getString(R.string.install_failed_downloading);
                    msg = AndroidUtilKt.getLocalizedText(context, "download_code_" + responseCodeException.getResponseCode(), url);
                } else {
                    title = context.getString(R.string.install_failed_downloading);
                    msg = context.getString(R.string.install_failed_downloading_detail, url);
                }
            } else {
                title = context.getString(R.string.install_failed_downloading);
                msg = context.getString(R.string.install_failed_downloading_detail, url) + "\n" + StringUtils.getStackTrace(exception.getCause());
            }
        } else if (exception instanceof UnsupportedInstallationException) {
            if (((UnsupportedInstallationException) exception).getReason() == UnsupportedInstallationException.FORGE_1_17_OPTIFINE_H1_PRE2) {
                title = context.getString(R.string.install_failed);
                msg = context.getString(R.string.install_failed_optifine_forge_1_17);
            } else {
                title = context.getString(R.string.install_failed);
                msg = context.getString(R.string.install_failed_optifine_conflict);
            }
        } else if (exception instanceof DefaultDependencyManager.UnsupportedLibraryInstallerException) {
            title = context.getString(R.string.install_failed);
            msg = context.getString(R.string.install_failed_install_online);
        } else if (exception instanceof ArtifactMalformedException || exception instanceof ZipException) {
            title = context.getString(R.string.install_failed);
            msg = context.getString(R.string.install_failed_malformed);
        } else if (exception instanceof GameAssetIndexDownloadTask.GameAssetIndexMalformedException) {
            title = context.getString(R.string.install_failed);
            msg = context.getString(R.string.assets_index_malformed);
        } else if (exception instanceof VersionMismatchException e) {
            title = context.getString(R.string.install_failed);
            msg = context.getString(R.string.install_failed_version_mismatch, e.getExpect(), e.getActual());
        } else if (exception instanceof CancellationException) {
            // Ignore cancel
            title = "";
            msg = "";
        } else {
            title = context.getString(R.string.install_failed);
            msg = StringUtils.getStackTrace(exception);
        }
        builder.setTitle(title);
        builder.setMessage(msg);
        if (!(exception instanceof CancellationException)) {
            builder.create().show();
        }
    }
}
