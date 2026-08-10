package io.github.yayimiko.tskskinswap.updater;

import android.content.Context;

import org.tukaani.xz.XZInputStream;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

final class GadgetRepository {
    private static final String URL_VALUE =
            "https://github.com/frida/frida/releases/download/17.16.4/"
                    + "frida-gadget-17.16.4-android-arm64.so.xz";
    private static final String COMPRESSED_SHA256 =
            "b1775f01dcd1224d16815b777c3df61fd12908411b24370e39dcf954dc855fcc";
    private static final String GADGET_SHA256 =
            "dce41a07abb815f7ccb567b2d3ec1874143ce907db9aff5def9b477297807fe2";

    private GadgetRepository() {}

    static File obtain(Context context, ProgressListener listener) throws Exception {
        File directory = new File(context.getFilesDir(), "runtime");
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IllegalStateException("无法创建运行时目录");
        }
        File gadget = new File(directory, "libfrida-gadget-17.16.4.so");
        if (gadget.isFile() && GADGET_SHA256.equals(ApkInspector.sha256(gadget))) {
            return gadget;
        }

        listener.onProgress("正在下载一次性运行组件（约 7 MB）……");
        File compressed = new File(directory, "gadget.xz.part");
        HttpURLConnection connection = (HttpURLConnection) new URL(URL_VALUE).openConnection();
        connection.setConnectTimeout(20_000);
        connection.setReadTimeout(60_000);
        connection.setRequestProperty("User-Agent", "TskSkinSwap-Updater/0.1");
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                throw new IllegalStateException("运行组件下载失败：HTTP " + connection.getResponseCode());
            }
            try (InputStream input = new BufferedInputStream(connection.getInputStream());
                 FileOutputStream output = new FileOutputStream(compressed)) {
                Streams.copy(input, output);
            }
        } finally {
            connection.disconnect();
        }
        if (!COMPRESSED_SHA256.equals(ApkInspector.sha256(compressed))) {
            throw new SecurityException("运行组件校验失败，请稍后重试");
        }
        File temporary = new File(directory, "gadget.so.part");
        try (XZInputStream input = new XZInputStream(new FileInputStream(compressed));
             FileOutputStream output = new FileOutputStream(temporary)) {
            Streams.copy(input, output);
        }
        if (!GADGET_SHA256.equals(ApkInspector.sha256(temporary))) {
            throw new SecurityException("解压后的运行组件校验失败");
        }
        if (gadget.exists() && !gadget.delete()) {
            throw new IllegalStateException("无法更新运行组件");
        }
        if (!temporary.renameTo(gadget)) {
            throw new IllegalStateException("无法保存运行组件");
        }
        // A failed cleanup is harmless; both files are in this app's private directory.
        compressed.delete();
        return gadget;
    }

    interface ProgressListener {
        void onProgress(String message);
    }
}
