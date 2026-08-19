package io.github.yayimiko.tskskinswap.updater;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

final class Streams {
    private Streams() {}

    static byte[] readAll(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        copy(input, output);
        return output.toByteArray();
    }

    static byte[] readLimited(InputStream input, int maximumBytes) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[64 * 1024];
        int count;
        int total = 0;
        while ((count = input.read(buffer)) >= 0) {
            total += count;
            if (total > maximumBytes) {
                throw new IOException("下载内容超过允许大小");
            }
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    static void copy(InputStream input, OutputStream output) throws IOException {
        copyLimited(input, output, Long.MAX_VALUE);
    }

    static long copyLimited(InputStream input, OutputStream output, long maximumBytes)
            throws IOException {
        byte[] buffer = new byte[1024 * 1024];
        int count;
        long total = 0;
        while ((count = input.read(buffer)) >= 0) {
            total += count;
            if (total > maximumBytes) {
                throw new IOException("安装包超过允许大小");
            }
            output.write(buffer, 0, count);
        }
        return total;
    }
}
