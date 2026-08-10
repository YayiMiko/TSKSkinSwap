package io.github.yayimiko.tskskinswap.updater;

import java.io.File;

final class ApkCandidate {
    final File file;
    final String label;
    final String packageName;
    final String versionName;
    final long versionCode;
    final String signerSha256;
    final boolean installedCopy;
    final boolean alreadyPatched;

    ApkCandidate(
            File file,
            String label,
            String packageName,
            String versionName,
            long versionCode,
            String signerSha256,
            boolean installedCopy,
            boolean alreadyPatched) {
        this.file = file;
        this.label = label;
        this.packageName = packageName;
        this.versionName = versionName;
        this.versionCode = versionCode;
        this.signerSha256 = signerSha256;
        this.installedCopy = installedCopy;
        this.alreadyPatched = alreadyPatched;
    }
}
