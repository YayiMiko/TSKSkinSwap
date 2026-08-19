package io.github.yayimiko.tskskinswap.updater;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.util.Locale;

final class UpdaterReleaseRepository {
    private static final String RELEASES_API =
            "https://api.github.com/repos/YayiMiko/TSKSkinSwap/releases?per_page=30";
    private static final String ASSET_PREFIX = "TskSkinSwap-Android-Phone-v";
    private static final String ASSET_SUFFIX = ".apk";
    private static final int MAX_METADATA_BYTES = 2 * 1024 * 1024;
    private final Context context;

    UpdaterReleaseRepository(Context context) {
        this.context = context;
    }

    ReleaseInfo findNewer(String currentVersion) throws Exception {
        HttpURLConnection connection = open(RELEASES_API);
        connection.setRequestProperty("Accept", "application/vnd.github+json");
        connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        connection.setRequestProperty("User-Agent", "TskSkinSwap-Android-Updater");
        try {
            requireSuccess(connection, "无法检查 GitHub 更新");
            byte[] body;
            try (InputStream input = connection.getInputStream()) {
                body = Streams.readLimited(input, MAX_METADATA_BYTES);
            }
            return parseLatest(new String(body, java.nio.charset.StandardCharsets.UTF_8),
                    currentVersion);
        } finally {
            connection.disconnect();
        }
    }

    File downloadAndVerify(ReleaseInfo release, ProgressListener listener) throws Exception {
        File directory = new File(context.getCacheDir(), "updater");
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IllegalStateException("无法创建更新器下载目录");
        }
        File output = new File(directory, "TskSkinSwap-Android-Updater.apk");
        File partial = new File(directory, output.getName() + ".part");
        if (partial.exists() && !partial.delete()) {
            throw new IllegalStateException("无法清理未完成的更新器下载");
        }

        HttpURLConnection connection = open(release.downloadUrl);
        connection.setRequestProperty("Accept", "application/octet-stream");
        connection.setRequestProperty("User-Agent", "TskSkinSwap-Android-Updater");
        try {
            requireSuccess(connection, "无法下载新版更新器");
            long total = connection.getContentLengthLong();
            if (release.size > 0 && total > 0 && total != release.size) {
                throw new IllegalStateException("GitHub 返回的更新器大小不一致");
            }
            long copied = 0;
            byte[] buffer = new byte[1024 * 1024];
            try (InputStream input = connection.getInputStream();
                 FileOutputStream file = new FileOutputStream(partial)) {
                int count;
                while ((count = input.read(buffer)) >= 0) {
                    file.write(buffer, 0, count);
                    copied += count;
                    if (total > 0) {
                        listener.onProgress("正在下载新版更新器…… "
                                + Math.min(100, copied * 100 / total) + "%");
                    }
                }
            }
            if (release.size > 0 && copied != release.size) {
                throw new IllegalStateException("新版更新器下载不完整");
            }
        } finally {
            connection.disconnect();
        }

        String digest = ApkInspector.sha256(partial);
        if (!digest.equals(release.sha256)) {
            throw new IllegalStateException("新版更新器校验失败，请稍后重试");
        }
        ApkCandidate candidate = ApkInspector.inspect(context, partial, "新版更新器", false);
        if (!context.getPackageName().equals(candidate.packageName)) {
            throw new IllegalStateException("GitHub 下载的文件不是本 MOD 更新器");
        }
        if (candidate.versionCode <= BuildConfig.VERSION_CODE) {
            throw new IllegalStateException("GitHub 下载的更新器版本没有更新");
        }
        String installedSigner = ApkInspector.installedSigner(context, context.getPackageName());
        if (!installedSigner.equals(candidate.signerSha256)) {
            throw new IllegalStateException("新版更新器签名不一致，已停止安装");
        }
        if (output.exists() && !output.delete()) {
            throw new IllegalStateException("无法替换旧的更新器下载文件");
        }
        if (!partial.renameTo(output)) {
            throw new IllegalStateException("无法保存新版更新器");
        }
        return output;
    }

    static ReleaseInfo parseLatest(String json, String currentVersion) throws Exception {
        JSONArray releases = new JSONArray(json);
        ReleaseInfo best = null;
        for (int i = 0; i < releases.length(); i++) {
            JSONObject release = releases.getJSONObject(i);
            if (release.optBoolean("draft") || release.optBoolean("prerelease")) {
                continue;
            }
            JSONArray assets = release.optJSONArray("assets");
            if (assets == null) {
                continue;
            }
            for (int j = 0; j < assets.length(); j++) {
                JSONObject asset = assets.getJSONObject(j);
                String name = asset.optString("name", "");
                String version = versionFromAsset(name);
                if (version == null || compareVersions(version, currentVersion) <= 0) {
                    continue;
                }
                String digest = asset.optString("digest", "").toLowerCase(Locale.ROOT);
                if (!digest.matches("sha256:[0-9a-f]{64}")) {
                    continue;
                }
                String url = asset.optString("browser_download_url", "");
                if (!isAllowedDownloadUrl(url)) {
                    continue;
                }
                ReleaseInfo candidate = new ReleaseInfo(
                        version,
                        name,
                        url,
                        digest.substring("sha256:".length()),
                        asset.optLong("size", -1));
                if (best == null || compareVersions(candidate.version, best.version) > 0) {
                    best = candidate;
                }
            }
        }
        return best;
    }

    static int compareVersions(String left, String right) {
        int[] a = parseVersion(left);
        int[] b = parseVersion(right);
        for (int i = 0; i < a.length; i++) {
            if (a[i] != b[i]) {
                return Integer.compare(a[i], b[i]);
            }
        }
        return 0;
    }

    private static int[] parseVersion(String version) {
        String normalized = version == null ? "" : version.trim();
        int suffix = normalized.indexOf('-');
        if (suffix >= 0) {
            normalized = normalized.substring(0, suffix);
        }
        String[] parts = normalized.split("\\.");
        if (parts.length != 3) {
            throw new IllegalArgumentException("无法识别更新器版本：" + version);
        }
        int[] result = new int[3];
        for (int i = 0; i < result.length; i++) {
            result[i] = Integer.parseInt(parts[i]);
        }
        return result;
    }

    private static String versionFromAsset(String name) {
        if (!name.startsWith(ASSET_PREFIX) || !name.endsWith(ASSET_SUFFIX)) {
            return null;
        }
        String version = name.substring(ASSET_PREFIX.length(),
                name.length() - ASSET_SUFFIX.length());
        return version.matches("[0-9]+\\.[0-9]+\\.[0-9]+") ? version : null;
    }

    private static boolean isAllowedDownloadUrl(String value) {
        try {
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme())
                    && "github.com".equalsIgnoreCase(uri.getHost());
        } catch (Exception ignored) {
            return false;
        }
    }

    private static HttpURLConnection open(String value) throws Exception {
        URL url = URI.create(value).toURL();
        if (!isAllowedConnectionHost(url)) {
            throw new IllegalStateException("更新地址不是受信任的 GitHub 地址");
        }
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(20_000);
        connection.setReadTimeout(60_000);
        connection.setInstanceFollowRedirects(true);
        return connection;
    }

    private static boolean isAllowedConnectionHost(URL url) {
        if (!"https".equalsIgnoreCase(url.getProtocol())) {
            return false;
        }
        String host = url.getHost().toLowerCase(Locale.ROOT);
        return host.equals("api.github.com")
                || host.equals("github.com")
                || host.endsWith(".githubusercontent.com");
    }

    private static void requireSuccess(HttpURLConnection connection, String message)
            throws Exception {
        int status = connection.getResponseCode();
        if (!isAllowedConnectionHost(connection.getURL())) {
            throw new IllegalStateException("GitHub 将更新请求跳转到了不受信任的地址");
        }
        if (status < 200 || status >= 300) {
            throw new IllegalStateException(message + "（HTTP " + status + "）");
        }
    }

    interface ProgressListener {
        void onProgress(String message);
    }

    static final class ReleaseInfo {
        final String version;
        final String assetName;
        final String downloadUrl;
        final String sha256;
        final long size;

        ReleaseInfo(String version, String assetName, String downloadUrl, String sha256,
                long size) {
            this.version = version;
            this.assetName = assetName;
            this.downloadUrl = downloadUrl;
            this.sha256 = sha256;
            this.size = size;
        }
    }
}
