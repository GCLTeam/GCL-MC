package com.tungsten.fcl.util;

import android.content.Context;
import android.system.Os;

import com.tungsten.fcl.R;
import com.tungsten.fclauncher.FCLauncher;
import com.tungsten.fclauncher.utils.Architecture;
import com.tungsten.fclcore.util.Logging;
import com.tungsten.fclcore.util.Pack200Utils;
import com.tungsten.fclcore.util.io.FileUtils;
import com.tungsten.fclcore.util.io.IOUtils;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Enumeration;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class RuntimeUtils {

    /**
     * 安装进度回调，回调运行在后台线程，实现方需自行切换到主线程刷新 UI。
     */
    public interface InstallListener {

        /**
         * 正在处理的文件（相对路径、压缩包内条目名等）。
         */
        void onUpdate(String detail);

        /**
         * 进入某个阶段，参数为 R.string 资源 id。
         */
        void onStage(int resId);
    }

    public static boolean isLatest(String targetDir, String srcDir) throws IOException {
        try (InputStream stream = RuntimeUtils.class.getResourceAsStream(srcDir + "/version")) {
            // assets 未声明版本时视为无需安装
            if (stream == null) {
                return true;
            }
            long version = Long.parseLong(IOUtils.readFullyAsString(stream).trim());
            File targetFile = new File(targetDir + "/version");
            if (!targetFile.exists()) return false;
            String installedVersion = FileUtils.readText(targetFile).trim();
            return !installedVersion.isEmpty() && Long.parseLong(installedVersion) == version;
        }
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    public static void install(Context context, String targetDir, String srcDir) throws IOException {
        install(context, targetDir, srcDir, null);
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    public static void install(Context context, String targetDir, String srcDir, InstallListener listener) throws IOException {
        FileUtils.deleteDirectory(new File(targetDir));
        new File(targetDir).mkdirs();
        copyAssets(context, srcDir, targetDir, listener);
    }

    public static void installJna(Context context, String targetDir, String srcDir) throws IOException {
        installJna(context, targetDir, srcDir, null);
    }

    public static void installJna(Context context, String targetDir, String srcDir, InstallListener listener) throws IOException {
        FileUtils.deleteDirectory(new File(targetDir));
        new File(targetDir).mkdirs();
        copyAssets(context, srcDir + "/version", targetDir + "/version", listener);
        // assets 按 <版本>/natives/<abi>/libjnidispatch.so 分架构存放，
        // 将当前架构的 so 复制到 <版本>/ 下，得到运行时加载所需的 libjnidispatch.so 结构
        String abi = Architecture.archAsStringAndroid(Architecture.getDeviceArchitecture());
        for (String version : context.getAssets().list(srcDir)) {
            String nativesDir = srcDir + "/" + version + "/natives/" + abi;
            if (context.getAssets().list(nativesDir).length > 0) {
                copyAssets(context, nativesDir, targetDir + "/" + version, listener);
            }
        }
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    public static void installJava(Context context, String targetDir, String srcDir) throws IOException {
        installJava(context, targetDir, srcDir, null);
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    public static void installJava(Context context, String targetDir, String srcDir, InstallListener listener) throws IOException {
        FileUtils.deleteDirectory(new File(targetDir));
        new File(targetDir).mkdirs();
        String universalPath = srcDir + "/universal.tar.xz";
        String archName = "bin-" + Architecture.archAsString(Architecture.getDeviceArchitecture()) + ".tar.xz";
        String archPath = srcDir + "/" + archName;
        String version = IOUtils.readFullyAsString(RuntimeUtils.class.getResourceAsStream("/assets/" + srcDir + "/version"));
        if (listener != null) {
            listener.onUpdate("universal.tar.xz");
        }
        uncompressTarXZ(context.getAssets().open(universalPath), new File(targetDir), listener);
        if (listener != null) {
            listener.onUpdate(archName);
        }
        uncompressTarXZ(context.getAssets().open(archPath), new File(targetDir), listener);
        FileUtils.writeText(new File(targetDir + "/version"), version);
        if (listener != null) {
            listener.onStage(R.string.splash_runtime_patching);
        }
        patchJava(context, targetDir);
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    public static void copyAssets(Context context, String src, String dest) throws IOException {
        copyAssets(context, src, dest, null);
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    public static void copyAssets(Context context, String src, String dest, InstallListener listener) throws IOException {
        int total = countAssetFiles(context, src);
        AtomicInteger done = new AtomicInteger();
        copyAssetsInternal(context, src, dest, src, total, done, listener);
    }

    private static int countAssetFiles(Context context, String path) throws IOException {
        String[] fileNames = context.getAssets().list(path);
        if (fileNames == null || fileNames.length == 0) {
            return 1;
        }
        int count = 0;
        for (String fileName : fileNames) {
            count += countAssetFiles(context, path.isEmpty() ? fileName : path + "/" + fileName);
        }
        return count;
    }

    private static void copyAssetsInternal(Context context, String src, String dest, String root, int total, AtomicInteger done, InstallListener listener) throws IOException {
        String[] fileNames = context.getAssets().list(src);
        if (fileNames != null && fileNames.length > 0) {
            File file = new File(dest);
            if (!file.exists())
                file.mkdirs();
            for (String fileName : fileNames) {
                copyAssetsInternal(context,
                        src.isEmpty() ? fileName : src + "/" + fileName,
                        dest + File.separator + fileName, root, total, done, listener);
            }
        } else {
            if (listener != null) {
                // 单文件直接复制时（src == root），相对路径取文件名
                String relative = src.equals(root) ? new File(src).getName() : src.substring(root.length() + 1);
                listener.onUpdate(relative + " (" + done.incrementAndGet() + "/" + total + ")");
            }
            File outFile = new File(dest);
            InputStream is = context.getAssets().open(src);
            FileOutputStream fos = new FileOutputStream(outFile);
            byte[] buffer = new byte[1024];
            int byteCount;
            while ((byteCount = is.read(buffer)) != -1) {
                fos.write(buffer, 0, byteCount);
            }
            fos.flush();
            is.close();
            fos.close();
        }
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    public static void uncompressTarXZ(final InputStream tarFileInputStream, final File dest) throws IOException {
        uncompressTarXZ(tarFileInputStream, dest, null);
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    public static void uncompressTarXZ(final InputStream tarFileInputStream, final File dest, final InstallListener listener) throws IOException {
        dest.mkdirs();
        TarArchiveInputStream tarIn = new TarArchiveInputStream(new XZCompressorInputStream(tarFileInputStream));
        TarArchiveEntry tarEntry = tarIn.getNextTarEntry();
        while (tarEntry != null) {
            if (listener != null && !tarEntry.isDirectory()) {
                listener.onUpdate(tarEntry.getName());
            }
            File destPath = new File(dest, tarEntry.getName());
            if (tarEntry.isSymbolicLink()) {
                Objects.requireNonNull(destPath.getParentFile()).mkdirs();
                try {
                    Os.symlink(tarEntry.getLinkName().replace("..", dest.getAbsolutePath()), new File(dest, tarEntry.getName()).getAbsolutePath());
                } catch (Throwable e) {
                    Logging.LOG.log(Level.WARNING, e.getMessage());
                }
            } else if (tarEntry.isDirectory()) {
                destPath.mkdirs();
                destPath.setExecutable(true);
            } else if (!destPath.exists() || destPath.length() != tarEntry.getSize()) {
                Objects.requireNonNull(destPath.getParentFile()).mkdirs();
                destPath.createNewFile();
                FileOutputStream os = new FileOutputStream(destPath);
                byte[] buffer = new byte[1024];
                int byteCount;
                while ((byteCount = tarIn.read(buffer)) != -1) {
                    os.write(buffer, 0, byteCount);
                }
                os.close();
            }
            tarEntry = tarIn.getNextTarEntry();
        }
        tarIn.close();
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    public static void patchJava(Context context, String javaPath) throws IOException {
        Pack200Utils.unpack(context.getApplicationInfo().nativeLibraryDir, javaPath);
        File dest = new File(javaPath);
        if (!dest.exists())
            return;
        String libFolder = FCLauncher.getJavaLibDir(javaPath);
        if (FCLauncher.isJDK8(javaPath)) {
            libFolder = "/jre" + libFolder;
        }
        File ftIn = new File(dest, libFolder + "/libfreetype.so.6");
        File ftOut = new File(dest, libFolder + "/libfreetype.so");
        if (ftIn.exists() && (!ftOut.exists() || ftIn.length() != ftOut.length())) {
            ftIn.renameTo(ftOut);
        }
        ftIn = new File(dest, FCLauncher.getJavaLibDir(javaPath) + "/libfreetype.so");
        if (FCLauncher.isJDK8(javaPath) && ftIn.exists()) {
            ftIn.renameTo(ftOut);
        }
        File fileLib = new File(dest, libFolder + "/libawt_xawt.so");
        fileLib.delete();
        FileUtils.copyFile(new File(context.getApplicationInfo().nativeLibraryDir, "libawt_xawt.so"), fileLib);
        // 补装 libjsound.so：jre17/21/25 资产原生缺失该库，jre8 自带的 ALSA 版在
        // Android 上无后端，统一替换为 OpenAL 后端的原生 Java Sound 实现
        File jsound = new File(context.getApplicationInfo().nativeLibraryDir, "libjsound.so");
        if (jsound.exists()) {
            File jsoundDest = new File(dest, libFolder + "/libjsound.so");
            jsoundDest.delete();
            FileUtils.copyFile(jsound, jsoundDest);
        }
    }

    // ===== 运行环境包：按需远程下载（1.2.0 起） =====
    // GCL 1.1.0 起 APK 只内置 JRE 21 与 LWJGL 3.4.1；JRE 8 / 17 / 25 与 LWJGL 3.3.3 由 Release runtime-1.1.0 分发。
    // 下载顺序：GitHub Releases 直链为主，豆包分享链接为镜像兜底；下载完成强制校验 SHA-256，失败自动重试。

    /**
     * 远程安装进度回调：在 {@link InstallListener} 基础上增加字节级下载进度，回调在后台线程。
     */
    public interface TransferListener extends InstallListener {

        /**
         * @param done  已下载字节数
         * @param total 总字节数，未知时为 -1
         */
        void onProgress(long done, long total);
    }

    /**
     * 一个运行环境包（zip 存储格式，内含 version 与 tar.xz）。
     */
    public static final class RemotePack {
        public final String id;
        public final String fileName;
        public final String[] urls;
        public final String sha256;
        public final long size;
        public final String version;

        RemotePack(String id, String fileName, String[] urls, String sha256, long size, String version) {
            this.id = id;
            this.fileName = fileName;
            this.urls = urls;
            this.sha256 = sha256;
            this.size = size;
            this.version = version;
        }
    }

    private static final String RUNTIME_PACK_BASE = "https://github.com/GCLTeam/GCL-MC/releases/download/runtime-1.1.0/";

    public static final RemotePack JRE8 = new RemotePack("jre8", "runtime-jre8.zip",
            new String[]{RUNTIME_PACK_BASE + "runtime-jre8.zip", "https://ghproxy.net/" + RUNTIME_PACK_BASE + "runtime-jre8.zip", "https://gh-proxy.com/" + RUNTIME_PACK_BASE + "runtime-jre8.zip"},
            "cc10518065767bd29288af60e8cc04ced650066201b4a227207db600edfb0122", 26770634L, "14");

    public static final RemotePack JRE17 = new RemotePack("jre17", "runtime-jre17.zip",
            new String[]{RUNTIME_PACK_BASE + "runtime-jre17.zip", "https://ghproxy.net/" + RUNTIME_PACK_BASE + "runtime-jre17.zip", "https://gh-proxy.com/" + RUNTIME_PACK_BASE + "runtime-jre17.zip"},
            "8ae36ac67a5d156721a86118dfd65da2f33cb77b8d74b33f10d638ae848c5183", 36607956L, "13");

    public static final RemotePack JRE25 = new RemotePack("jre25", "runtime-jre25.zip",
            new String[]{RUNTIME_PACK_BASE + "runtime-jre25.zip", "https://ghproxy.net/" + RUNTIME_PACK_BASE + "runtime-jre25.zip", "https://gh-proxy.com/" + RUNTIME_PACK_BASE + "runtime-jre25.zip"},
            "7312db1f5d121683217cfe7f9a0a5ed34e63479caaf2cf9c581c1fbf9f0ae6d5", 49160915L, "5");

    public static final RemotePack LWJGL_333 = new RemotePack("3.3.3", "runtime-lwjgl-3.3.3.zip",
            new String[]{RUNTIME_PACK_BASE + "runtime-lwjgl-3.3.3.zip", "https://aka.doubaocdn.com/s/GhCN9SC9Zc", "https://ghproxy.net/" + RUNTIME_PACK_BASE + "runtime-lwjgl-3.3.3.zip", "https://gh-proxy.com/" + RUNTIME_PACK_BASE + "runtime-lwjgl-3.3.3.zip"},
            "f793684d57c8fcd243dc4b64ce30333640c9d411c5d66621c10c26d3d0804ea2", 54561464L, "1795350577220");

    private static boolean isExpectedVersion(String dir, String expectedVersion) {
        File versionFile = new File(dir, "version");
        if (!versionFile.exists()) {
            return false;
        }
        try {
            return expectedVersion.equals(FileUtils.readText(versionFile).trim());
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * 远程 JRE（jre8 / jre17 / jre25）是否已经安装到目标目录。
     */
    public static boolean isRemoteJavaInstalled(String targetDir, RemotePack pack) {
        return isExpectedVersion(targetDir, pack.version);
    }

    /**
     * LWJGL 3.3.3 远程包是否已安装到 {@code <lwjglDir>/3.3.3}。
     */
    public static boolean isRemoteLwjglInstalled(String lwjglDir) {
        return isExpectedVersion(lwjglDir + "/3.3.3", LWJGL_333.version);
    }

    private static String sha256Hex(File file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IOException("SHA-256 unavailable", e);
        }
        try (InputStream is = new java.io.FileInputStream(file)) {
            byte[] buffer = new byte[65536];
            int n;
            while ((n = is.read(buffer)) != -1) {
                digest.update(buffer, 0, n);
            }
        }
        StringBuilder sb = new StringBuilder(64);
        for (byte b : digest.digest()) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    /**
     * 确保运行包 zip 已完整下载并校验通过；命中缓存（大小与 SHA-256 一致）时直接复用。
     */
    private static File ensurePack(RemotePack pack, File cacheDir, TransferListener listener) throws IOException {
        //noinspection ResultOfMethodCallIgnored
        cacheDir.mkdirs();
        File zip = new File(cacheDir, pack.fileName);
        if (zip.exists() && zip.length() == pack.size && pack.sha256.equalsIgnoreCase(sha256Hex(zip))) {
            return zip;
        }
        if (zip.exists()) {
            //noinspection ResultOfMethodCallIgnored
            zip.delete();
        }
        File part = new File(cacheDir, pack.fileName + ".part");
        IOException lastError = null;
        for (int urlIndex = 0; urlIndex < pack.urls.length; urlIndex++) {
            for (int attempt = 0; attempt < 2; attempt++) {
                String source = urlIndex == 0 ? "GitHub" : "mirror";
                try {
                    if (listener != null) {
                        listener.onUpdate(pack.fileName + " · " + source);
                    }
                    downloadOnce(pack.urls[urlIndex], part, pack.size, listener);
                    if (listener != null) {
                        listener.onStage(R.string.splash_runtime_verifying);
                    }
                    String actual = sha256Hex(part);
                    if (!pack.sha256.equalsIgnoreCase(actual)) {
                        //noinspection ResultOfMethodCallIgnored
                        part.delete();
                        throw new IOException("SHA-256 mismatch for " + pack.fileName + ": " + actual);
                    }
                    if (zip.exists() && !zip.delete()) {
                        throw new IOException("Cannot replace cached " + zip);
                    }
                    if (!part.renameTo(zip)) {
                        throw new IOException("Cannot move " + part + " to " + zip);
                    }
                    return zip;
                } catch (IOException e) {
                    lastError = e;
                    Logging.LOG.log(Level.WARNING, "Download runtime pack failed (" + source + ", attempt " + (attempt + 1) + "): " + pack.urls[urlIndex] + " -> " + e.getMessage());
                }
            }
        }
        //noinspection ResultOfMethodCallIgnored
        part.delete();
        throw new IOException("Failed to download " + pack.fileName, lastError);
    }

    private static void downloadOnce(String url, File part, long expectedSize, TransferListener listener) throws IOException {
        long existing = part.exists() ? part.length() : 0;
        if (expectedSize > 0 && existing > expectedSize) {
            //noinspection ResultOfMethodCallIgnored
            part.delete();
            existing = 0;
        }
        if (expectedSize > 0 && existing == expectedSize) {
            return;
        }
        String current = url;
        for (int redirect = 0; redirect < 6; redirect++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "GCL-Android");
            conn.setRequestProperty("Accept", "*/*");
            if (existing > 0) {
                conn.setRequestProperty("Range", "bytes=" + existing + "-");
            }
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER || code == 307 || code == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null) {
                    throw new IOException("Redirect without Location: " + current);
                }
                current = new URL(new URL(current), location).toString();
                continue;
            }
            if (code == 416 && expectedSize > 0 && part.length() == expectedSize) {
                conn.disconnect();
                return;
            }
            if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                conn.disconnect();
                throw new IOException("HTTP " + code + " for " + current);
            }
            boolean append = code == HttpURLConnection.HTTP_PARTIAL && existing > 0;
            long startOffset = append ? existing : 0;
            long contentLength = conn.getContentLengthLong();
            long total = expectedSize > 0 ? expectedSize : (contentLength >= 0 ? startOffset + contentLength : -1);
            try (InputStream is = conn.getInputStream();
                 FileOutputStream fos = new FileOutputStream(part, append)) {
                byte[] buffer = new byte[16384];
                int n;
                long done = startOffset;
                while ((n = is.read(buffer)) != -1) {
                    fos.write(buffer, 0, n);
                    done += n;
                    if (listener != null) {
                        listener.onProgress(done, total);
                    }
                }
                fos.flush();
            } finally {
                conn.disconnect();
            }
            if (expectedSize > 0 && part.length() != expectedSize) {
                throw new IOException("Size mismatch for " + url + ": " + part.length() + " != " + expectedSize);
            }
            return;
        }
        throw new IOException("Too many redirects: " + url);
    }

    private static InstallListener bridge(final TransferListener listener) {
        if (listener == null) {
            return null;
        }
        return new InstallListener() {
            @Override
            public void onUpdate(String detail) {
                listener.onUpdate(detail);
            }

            @Override
            public void onStage(int resId) {
                listener.onStage(resId);
            }
        };
    }

    /**
     * 下载并安装远程 JRE 包到 {@code targetDir}。先在临时目录解压并打补丁，全部成功后再替换目标目录，失败不留半成品。
     */
    public static void installJavaRemote(Context context, String targetDir, RemotePack pack, TransferListener listener) throws IOException {
        File cacheDir = new File(context.getCacheDir(), "runtime-packs");
        File zip = ensurePack(pack, cacheDir, listener);
        File tmpDir = new File(targetDir + ".remote-tmp");
        File dest = new File(targetDir);
        FileUtils.deleteDirectory(tmpDir);
        //noinspection ResultOfMethodCallIgnored
        tmpDir.mkdirs();
        try (ZipFile zipFile = new ZipFile(zip)) {
            String base = pack.id + "/";
            ZipEntry versionEntry = zipFile.getEntry(base + "version");
            if (versionEntry == null) {
                throw new IOException("Invalid runtime pack " + pack.fileName + ": missing " + base + "version");
            }
            String version;
            try (InputStream is = zipFile.getInputStream(versionEntry)) {
                version = IOUtils.readFullyAsString(is).trim();
            }
            if (!pack.version.equals(version)) {
                throw new IOException("Unexpected runtime version " + version + " in " + pack.fileName);
            }
            String archName = "bin-" + Architecture.archAsString(Architecture.getDeviceArchitecture()) + ".tar.xz";
            ZipEntry universal = zipFile.getEntry(base + "universal.tar.xz");
            ZipEntry arch = zipFile.getEntry(base + archName);
            if (universal == null || arch == null) {
                throw new IOException("Runtime pack " + pack.fileName + " has no files for " + archName);
            }
            if (listener != null) {
                listener.onUpdate("universal.tar.xz");
            }
            try (InputStream is = zipFile.getInputStream(universal)) {
                uncompressTarXZ(is, tmpDir, bridge(listener));
            }
            if (listener != null) {
                listener.onUpdate(archName);
            }
            try (InputStream is = zipFile.getInputStream(arch)) {
                uncompressTarXZ(is, tmpDir, bridge(listener));
            }
            FileUtils.writeText(new File(tmpDir, "version"), version);
            if (listener != null) {
                listener.onStage(R.string.splash_runtime_patching);
            }
            patchJava(context, tmpDir.getAbsolutePath());
            FileUtils.deleteDirectory(dest);
            if (!tmpDir.renameTo(dest)) {
                throw new IOException("Cannot move runtime into " + targetDir);
            }
        } catch (IOException | RuntimeException e) {
            FileUtils.deleteDirectory(tmpDir);
            throw e instanceof IOException ? (IOException) e : new IOException(e);
        }
        //noinspection ResultOfMethodCallIgnored
        zip.delete();
    }

    /**
     * 下载并安装 LWJGL 3.3.3 远程包到 {@code <lwjglDir>/3.3.3}，不影响同目录下内置的 3.4.1。
     */
    public static void installLwjglRemote(Context context, String lwjglDir, TransferListener listener) throws IOException {
        RemotePack pack = LWJGL_333;
        File cacheDir = new File(context.getCacheDir(), "runtime-packs");
        File zip = ensurePack(pack, cacheDir, listener);
        File parent = new File(context.getCacheDir(), "lwjgl-remote");
        FileUtils.deleteDirectory(parent);
        //noinspection ResultOfMethodCallIgnored
        parent.mkdirs();
        String canonicalParent = parent.getCanonicalPath() + File.separator;
        try (ZipFile zipFile = new ZipFile(zip)) {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            long done = 0;
            long total = 0;
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!name.startsWith(pack.id + "/")) {
                    continue;
                }
                File out = new File(parent, name);
                if (!out.getCanonicalPath().startsWith(canonicalParent)) {
                    throw new IOException("Illegal zip entry " + name);
                }
                if (entry.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    out.mkdirs();
                    continue;
                }
                File outParent = out.getParentFile();
                if (outParent != null) {
                    //noinspection ResultOfMethodCallIgnored
                    outParent.mkdirs();
                }
                try (InputStream is = zipFile.getInputStream(entry);
                     FileOutputStream fos = new FileOutputStream(out)) {
                    byte[] buffer = new byte[16384];
                    int n;
                    while ((n = is.read(buffer)) != -1) {
                        fos.write(buffer, 0, n);
                        done += n;
                        if (listener != null) {
                            listener.onProgress(done, zip.length());
                        }
                    }
                }
            }
        }
        File staged = new File(parent, pack.id);
        File stagedVersion = new File(staged, "version");
        if (!stagedVersion.exists() || !pack.version.equals(FileUtils.readText(stagedVersion).trim())) {
            FileUtils.deleteDirectory(parent);
            throw new IOException("Invalid " + pack.fileName + ": missing version " + pack.version);
        }
        File targetDir = new File(lwjglDir);
        //noinspection ResultOfMethodCallIgnored
        targetDir.mkdirs();
        File target = new File(targetDir, pack.id);
        File backup = new File(targetDir, pack.id + ".old");
        FileUtils.deleteDirectory(backup);
        if (target.exists() && !target.renameTo(backup)) {
            throw new IOException("Cannot move old LWJGL aside: " + target);
        }
        if (!staged.renameTo(target)) {
            if (backup.exists()) {
                //noinspection ResultOfMethodCallIgnored
                backup.renameTo(target);
            }
            throw new IOException("Cannot move LWJGL into " + target);
        }
        FileUtils.deleteDirectory(backup);
        FileUtils.deleteDirectory(parent);
        //noinspection ResultOfMethodCallIgnored
        zip.delete();
    }

}
