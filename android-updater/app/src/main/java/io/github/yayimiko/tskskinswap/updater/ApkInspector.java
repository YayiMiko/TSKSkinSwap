package io.github.yayimiko.tskskinswap.updater;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class ApkInspector {
    static final String OFFICIAL_PACKAGE = "jp.co.fanzagames.twinklestarknightsx_a";
    static final String SCRIPT_ENTRY = "lib/arm64-v8a/libfrida-gadget.script.so";
    static final String MARKER_ENTRY = "assets/tskskinswap/updater.json";
    private static final byte[] PATCH_MARKER = "TSK_SKIN_SWAP_EMBEDDED".getBytes();

    private ApkInspector() {}

    static ApkCandidate inspect(Context context, File file, String label, boolean installedCopy)
            throws Exception {
        PackageManager pm = context.getPackageManager();
        PackageInfo info = pm.getPackageArchiveInfo(
                file.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
        if (info == null || info.packageName == null) {
            throw new IllegalArgumentException("无法读取 APK 信息");
        }
        long versionCode = info.getLongVersionCode();
        Signature[] signers = info.signingInfo == null
                ? info.signatures
                : (info.signingInfo.hasMultipleSigners()
                        ? info.signingInfo.getApkContentsSigners()
                        : info.signingInfo.getSigningCertificateHistory());
        if (signers == null || signers.length != 1) {
            throw new IllegalArgumentException("APK 签名数量异常");
        }
        return new ApkCandidate(
                file,
                label,
                info.packageName,
                info.versionName == null ? "未知" : info.versionName,
                versionCode,
                sha256(signers[0].toByteArray()),
                installedCopy,
                containsPatchMarker(file),
                readPatchId(file));
    }

    static String installedSigner(Context context, String packageName) throws Exception {
        PackageInfo info = context.getPackageManager().getPackageInfo(
                packageName, PackageManager.GET_SIGNING_CERTIFICATES);
        Signature[] signers = info.signingInfo.hasMultipleSigners()
                ? info.signingInfo.getApkContentsSigners()
                : info.signingInfo.getSigningCertificateHistory();
        if (signers.length != 1) {
            throw new IllegalStateException("已安装应用的签名数量异常");
        }
        return sha256(signers[0].toByteArray());
    }

    static String sha256(byte[] data) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
        StringBuilder result = new StringBuilder(digest.length * 2);
        for (byte value : digest) {
            result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        }
        return result.toString();
    }

    static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[1024 * 1024];
        try (FileInputStream input = new FileInputStream(file)) {
            int count;
            while ((count = input.read(buffer)) >= 0) {
                digest.update(buffer, 0, count);
            }
        }
        return sha256Digest(digest.digest());
    }

    private static String sha256Digest(byte[] digest) {
        StringBuilder result = new StringBuilder(digest.length * 2);
        for (byte value : digest) {
            result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        }
        return result.toString();
    }

    private static boolean containsPatchMarker(File file) {
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry entry = zip.getEntry(SCRIPT_ENTRY);
            if (entry == null || entry.getSize() > 8 * 1024 * 1024) {
                return false;
            }
            byte[] data = Streams.readAll(zip.getInputStream(entry));
            outer:
            for (int i = 0; i <= data.length - PATCH_MARKER.length; i++) {
                for (int j = 0; j < PATCH_MARKER.length; j++) {
                    if (data[i + j] != PATCH_MARKER[j]) {
                        continue outer;
                    }
                }
                return true;
            }
        } catch (Exception ignored) {
            // Metadata validation reports malformed APKs separately.
        }
        return false;
    }

    static String readPatchId(File file) {
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry entry = zip.getEntry(MARKER_ENTRY);
            if (entry == null || entry.getSize() < 0 || entry.getSize() > 8 * 1024) {
                return "";
            }
            JSONObject marker = new JSONObject(new String(
                    Streams.readAll(zip.getInputStream(entry)),
                    java.nio.charset.StandardCharsets.UTF_8));
            if (!"TSK Skin Swap".equals(marker.optString("product", ""))) {
                return "";
            }
            String patchId = marker.optString("patchId", "");
            return patchId.matches("[0-9a-f]{8}-[0-9a-f-]{27,}") ? patchId : "";
        } catch (Exception ignored) {
            return "";
        }
    }
}
