package io.github.yayimiko.tskskinswap.updater;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.net.Uri;
import android.os.Environment;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class GameSourceDiscovery {
    private static final String PREFS = "source-trust";
    private static final String OFFICIAL_SIGNER = "official-signer-sha256";
    private static final long MAX_INCOMING_APK_BYTES = 1024L * 1024 * 1024;
    private final Context context;

    GameSourceDiscovery(Context context) {
        this.context = context;
    }

    List<ApkCandidate> discover(Intent incomingIntent) throws Exception {
        List<ApkCandidate> inspected = new ArrayList<>();
        Set<String> paths = new HashSet<>();
        File incoming = copyIncoming(incomingIntent);
        if (incoming != null) {
            String label = incomingIntent != null
                    && Intent.ACTION_INSTALL_PACKAGE.equals(incomingIntent.getAction())
                    ? "收到的官方更新包"
                    : "刚刚打开的安装包";
            inspectIfUnique(inspected, paths, incoming, label, false);
        }

        ApkCandidate installed = inspectInstalled();
        if (installed != null) {
            inspected.add(installed);
            paths.add(installed.file.getCanonicalPath());
            rememberOfficialSigner(installed);
        }

        if (Environment.isExternalStorageManager()) {
            File downloads = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS);
            List<File> files = new ArrayList<>();
            collectApks(downloads, 0, files);
            files.sort(Comparator.comparingLong(File::lastModified).reversed());
            for (int i = 0; i < Math.min(files.size(), 30); i++) {
                inspectIfUnique(inspected, paths, files.get(i), "下载目录", false);
            }
        }

        String trustedSigner = trustedOfficialSigner();
        List<ApkCandidate> trusted = new ArrayList<>();
        for (ApkCandidate candidate : inspected) {
            if (!ApkInspector.OFFICIAL_PACKAGE.equals(candidate.packageName)) {
                continue;
            }
            if (candidate.alreadyPatched || candidate.signerSha256.equals(trustedSigner)) {
                trusted.add(candidate);
            }
        }
        trusted.sort(Comparator
                .comparingLong((ApkCandidate value) -> value.versionCode).reversed()
                .thenComparing(value -> value.installedCopy ? 1 : 0));
        return trusted;
    }

    private ApkCandidate inspectInstalled() {
        try {
            ApplicationInfo app = context.getPackageManager().getApplicationInfo(
                    ApkInspector.OFFICIAL_PACKAGE, 0);
            if (app.splitSourceDirs != null && app.splitSourceDirs.length > 0) {
                return null;
            }
            return ApkInspector.inspect(
                    context, new File(app.sourceDir), "手机中已安装的版本", true);
        } catch (Exception ignored) {
            return null;
        }
    }

    private void rememberOfficialSigner(ApkCandidate installed) {
        if (installed.alreadyPatched) {
            return;
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(OFFICIAL_SIGNER, installed.signerSha256)
                .apply();
    }

    private String trustedOfficialSigner() {
        SharedPreferences preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return preferences.getString(OFFICIAL_SIGNER, "");
    }

    private void inspectIfUnique(
            List<ApkCandidate> output,
            Set<String> paths,
            File file,
            String label,
            boolean installedCopy) {
        try {
            String canonical = file.getCanonicalPath();
            if (!paths.add(canonical)) {
                return;
            }
            output.add(ApkInspector.inspect(context, file, label, installedCopy));
        } catch (Exception ignored) {
            // Unrelated and incomplete APKs in Downloads are intentionally ignored.
        }
    }

    private File copyIncoming(Intent intent) throws Exception {
        if (intent == null) {
            return null;
        }
        Uri uri = null;
        if (Intent.ACTION_VIEW.equals(intent.getAction())
                || Intent.ACTION_INSTALL_PACKAGE.equals(intent.getAction())) {
            uri = intent.getData();
        } else if (Intent.ACTION_SEND.equals(intent.getAction())) {
            uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        }
        if (uri == null) {
            return null;
        }
        File target = new File(context.getCacheDir(), "incoming/source.apk");
        File parent = target.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IllegalStateException("无法创建安装包缓存目录");
        }
        try (InputStream input = context.getContentResolver().openInputStream(uri);
             FileOutputStream output = new FileOutputStream(target)) {
            if (input == null) {
                throw new IllegalArgumentException("无法读取收到的安装包");
            }
            Streams.copyLimited(input, output, MAX_INCOMING_APK_BYTES);
        }
        return target;
    }

    private void collectApks(File directory, int depth, List<File> output) {
        if (directory == null || depth > 2) {
            return;
        }
        File[] children = directory.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child.isDirectory()) {
                collectApks(child, depth + 1, output);
            } else if (child.length() > 50L * 1024 * 1024
                    && child.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                output.add(child);
            }
        }
    }
}
