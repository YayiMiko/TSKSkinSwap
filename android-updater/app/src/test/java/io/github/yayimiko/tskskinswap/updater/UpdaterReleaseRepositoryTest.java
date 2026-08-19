package io.github.yayimiko.tskskinswap.updater;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class UpdaterReleaseRepositoryTest {
    private static final String DIGEST =
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";

    @Test
    public void selectsNewestFormalUpdaterAsset() throws Exception {
        String json = "["
                + release("0.5.1", false, false, "sha256:" + DIGEST, "github.com") + ","
                + release("0.6.0", false, false, "sha256:" + DIGEST, "github.com") + ","
                + release("0.7.0", false, true, "sha256:" + DIGEST, "github.com")
                + "]";

        UpdaterReleaseRepository.ReleaseInfo result =
                UpdaterReleaseRepository.parseLatest(json, "0.5.0");

        assertEquals("0.6.0", result.version);
        assertEquals(DIGEST, result.sha256);
        assertEquals(1234, result.size);
    }

    @Test
    public void ignoresCurrentVersionAndDeveloperSuffix() throws Exception {
        String json = "[" + release(
                "0.5.1", false, false, "sha256:" + DIGEST, "github.com") + "]";

        assertNull(UpdaterReleaseRepository.parseLatest(json, "0.5.1-dev"));
    }

    @Test
    public void rejectsMissingDigestAndForeignDownloadHost() throws Exception {
        String json = "["
                + release("0.6.0", false, false, "", "github.com") + ","
                + release("0.7.0", false, false, "sha256:" + DIGEST, "example.com")
                + "]";

        assertNull(UpdaterReleaseRepository.parseLatest(json, "0.5.0"));
    }

    @Test
    public void comparesSemanticVersionsNumerically() {
        assertTrue(UpdaterReleaseRepository.compareVersions("0.10.0", "0.9.9") > 0);
        assertEquals(0, UpdaterReleaseRepository.compareVersions("0.5.1-dev", "0.5.1"));
    }

    private static String release(
            String version,
            boolean draft,
            boolean prerelease,
            String digest,
            String host) {
        return "{\"draft\":" + draft
                + ",\"prerelease\":" + prerelease
                + ",\"assets\":[{\"name\":\"TskSkinSwap-Android-Phone-v"
                + version + ".apk\",\"browser_download_url\":\"https://" + host
                + "/YayiMiko/TSKSkinSwap/releases/download/android-v" + version
                + "/TskSkinSwap-Android-Phone-v" + version + ".apk\",\"digest\":\""
                + digest + "\",\"size\":1234}]}";
    }
}
