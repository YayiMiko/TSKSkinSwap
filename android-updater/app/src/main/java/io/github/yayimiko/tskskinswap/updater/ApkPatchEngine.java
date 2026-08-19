package io.github.yayimiko.tskskinswap.updater;

import android.content.Context;

import com.android.apksig.ApkSigner;
import com.android.zipflinger.BytesSource;
import com.android.zipflinger.Entry;
import com.android.zipflinger.LargeFileSource;
import com.android.zipflinger.ZipArchive;
import com.android.zipflinger.ZipSource;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class ApkPatchEngine {
    private static final String DEX_ENTRY = "classes.dex";
    private static final String GADGET_ENTRY = "lib/arm64-v8a/libfrida-gadget.so";
    private static final String CONFIG_ENTRY = "lib/arm64-v8a/libfrida-gadget.config.so";
    private static final String SCRIPT_ENTRY = ApkInspector.SCRIPT_ENTRY;
    private static final String MARKER_ENTRY = ApkInspector.MARKER_ENTRY;
    private static final Pattern SIGNATURE_ENTRY = Pattern.compile(
            "META-INF/(?:MANIFEST\\.MF|[^/]+\\.(?:SF|RSA|DSA|EC))",
            Pattern.CASE_INSENSITIVE);

    private final Context context;

    ApkPatchEngine(Context context) {
        this.context = context;
    }

    PatchResult patch(ApkCandidate source, GadgetRepository.ProgressListener listener)
            throws Exception {
        if (!ApkInspector.OFFICIAL_PACKAGE.equals(source.packageName)) {
            throw new IllegalArgumentException("只支持闪耀星骑士官方安卓包");
        }
        File gadget = GadgetRepository.obtain(context, listener);
        listener.onProgress("正在制作 MOD 安装包，请不要锁屏……");
        File outputDirectory = new File(context.getCacheDir(), "patched");
        if (!outputDirectory.isDirectory() && !outputDirectory.mkdirs()) {
            throw new IllegalStateException("无法创建输出目录");
        }
        File unsigned = new File(outputDirectory, "game-unsigned.apk");
        File signed = new File(outputDirectory, "TskSkinSwap-" + source.versionCode + ".apk");
        String patchId = UUID.randomUUID().toString();
        writePatchedZip(source.file, gadget, unsigned, patchId);

        listener.onProgress("正在使用本机固定密钥签名……");
        SigningKey key = SigningKey.obtain(context);
        ApkSigner.SignerConfig signer = new ApkSigner.SignerConfig.Builder(
                "TSK Skin Swap",
                key.privateKey,
                Collections.singletonList(key.certificate)).build();
        new ApkSigner.Builder(Collections.singletonList(signer))
                .setInputApk(unsigned)
                .setOutputApk(signed)
                .setV1SigningEnabled(false)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(true)
                .setV4SigningEnabled(false)
                .build()
                .sign();

        ApkCandidate result = ApkInspector.inspect(context, signed, "制作完成", false);
        if (!result.packageName.equals(source.packageName)
                || result.versionCode != source.versionCode
                || !result.signerSha256.equals(key.digest())
                || !result.alreadyPatched
                || !patchId.equals(result.patchId)) {
            throw new SecurityException("制作结果校验失败，未打开系统安装界面");
        }
        return new PatchResult(signed, result, key.digest());
    }

    private void writePatchedZip(File source, File gadget, File output, String patchId)
            throws Exception {
        byte[] runtime;
        try (InputStream input = context.getAssets().open("tskskinswap.js")) {
            runtime = Streams.readAll(input);
        }
        byte[] script = ("// TSK_SKIN_SWAP_EMBEDDED\n(function () {\n"
                + new String(runtime, StandardCharsets.UTF_8)
                + "\n}).call(globalThis);\n").getBytes(StandardCharsets.UTF_8);
        byte[] config = ("{\"interaction\":{\"type\":\"script\","
                + "\"path\":\"libfrida-gadget.script.so\",\"on_load\":\"resume\"}}")
                .getBytes(StandardCharsets.UTF_8);
        byte[] marker = ("{\"schemaVersion\":2,\"product\":\"TSK Skin Swap\","
                + "\"patchId\":\"" + patchId + "\"}")
                .getBytes(StandardCharsets.UTF_8);

        byte[] dex;
        try (ZipFile input = new ZipFile(source)) {
            ZipEntry entry = input.getEntry(DEX_ENTRY);
            if (entry == null) {
                throw new IllegalArgumentException("官方 APK 缺少 classes.dex");
            }
            dex = DexInjector.inject(Streams.readAll(input.getInputStream(entry)));
        }

        if (output.exists() && !output.delete()) {
            throw new IllegalStateException("无法替换旧的临时安装包");
        }
        Map<String, Entry> entries = ZipArchive.listEntries(source.toPath());
        Set<String> selectedNames = new HashSet<>();
        ZipSource unchanged = new ZipSource(source.toPath());
        for (Map.Entry<String, Entry> item : entries.entrySet()) {
            String name = item.getKey();
            if (!selectedNames.add(name)) {
                throw new IllegalArgumentException("官方 APK 含有重复文件：" + name);
            }
            if (SIGNATURE_ENTRY.matcher(name).matches()
                    || DEX_ENTRY.equals(name)
                    || GADGET_ENTRY.equals(name)
                    || CONFIG_ENTRY.equals(name)
                    || SCRIPT_ENTRY.equals(name)
                    || MARKER_ENTRY.equals(name)) {
                continue;
            }
            Entry entry = item.getValue();
            long alignment = entry.isCompressed()
                    ? 0
                    : (name.endsWith(".so") ? 4096 : 4);
            unchanged.select(name, name, ZipSource.COMPRESSION_NO_CHANGE, alignment);
        }
        try (ZipArchive destination = new ZipArchive(output)) {
            destination.add(unchanged);
            destination.add(new BytesSource(dex, DEX_ENTRY, 9));
            destination.add(new LargeFileSource(gadget.toPath(), GADGET_ENTRY, 9));
            destination.add(new BytesSource(config, CONFIG_ENTRY, 9));
            destination.add(new BytesSource(script, SCRIPT_ENTRY, 9));
            destination.add(new BytesSource(marker, MARKER_ENTRY, 9));
        }
    }

    static final class PatchResult {
        final File apk;
        final ApkCandidate identity;
        final String signerSha256;

        PatchResult(File apk, ApkCandidate identity, String signerSha256) {
            this.apk = apk;
            this.identity = identity;
            this.signerSha256 = signerSha256;
        }
    }
}
