package io.github.yayimiko.tskskinswap.updater;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int REQUEST_UNINSTALL_GAME = 1001;
    private static final int REQUEST_INSTALL_GAME = 1002;
    private static final int REQUEST_INSTALL_UPDATER = 1003;
    private static final int REQUEST_OPEN_OFFICIAL_APK = 1004;
    private static final int REQUEST_UNINSTALL_FOR_OFFICIAL_UPDATE = 1005;
    private static final int REQUEST_UNINSTALL_UPDATED_OFFICIAL = 1006;
    private static final String WORKFLOW_PREFS = "install-workflow";
    private static final String PENDING_APK = "pending-apk";
    private static final String PENDING_SIGNER = "pending-signer";
    private static final String PENDING_VERSION = "pending-version";
    private static final String PENDING_PATCH_ID = "pending-patch-id";
    private static final int PURPLE = Color.rgb(103, 75, 169);
    private static final int DEEP_PURPLE = Color.rgb(54, 39, 88);
    private static final int TEXT = Color.rgb(67, 61, 77);
    private static final int MUTED = Color.rgb(116, 108, 128);
    private static final int BACKGROUND = Color.rgb(248, 246, 252);

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private TextView sourceCard;
    private TextView status;
    private Button findButton;
    private Button patchButton;
    private Button selectApkButton;
    private Button updaterUpdateButton;
    private ProgressBar progress;
    private ApkCandidate selected;
    private Intent incomingIntent;
    private File pendingApk;
    private String pendingSigner;
    private long pendingVersion;
    private String pendingPatchId;
    private boolean waitingForInstallPermission;
    private boolean waitingForInstaller;
    private boolean waitingForUpdaterInstallPermission;
    private boolean waitingForUpdaterInstaller;
    private File pendingUpdaterApk;
    private UpdaterReleaseRepository.ReleaseInfo availableUpdaterRelease;
    private OfficialUpdateWorkflow officialUpdate;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        incomingIntent = getIntent();
        officialUpdate = new OfficialUpdateWorkflow(this);
        setContentView(buildLayout());
        restorePendingInstall();
        findButton.setOnClickListener(view -> beginDiscovery());
        patchButton.setOnClickListener(view -> beginPatch());
        beginDiscovery();
        beginUpdaterCheck();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        incomingIntent = intent;
        beginDiscovery();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (waitingForUpdaterInstallPermission && InstallLauncher.canInstall(this)) {
            waitingForUpdaterInstallPermission = false;
            launchUpdaterInstaller();
            return;
        }
        if (waitingForInstallPermission && InstallLauncher.canInstall(this)) {
            waitingForInstallPermission = false;
            launchPendingInstaller();
            return;
        }
        if (waitingForInstaller && isPendingInstallCompleted()) {
            waitingForInstaller = false;
            finishInstallation();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_UNINSTALL_GAME) {
            if (isGameInstalled()) {
                showRetryDialog(
                        "尚未完成卸载",
                        "需要先卸载官方版，才能安装 MOD 版。",
                        this::confirmFirstInstall);
            } else {
                requestInstallPermissionOrInstall();
            }
            return;
        }
        if (requestCode == REQUEST_INSTALL_GAME) {
            waitingForInstaller = false;
            if (isPendingInstallCompleted()) {
                finishInstallation();
            } else {
                showRetryDialog(
                        "尚未完成安装",
                        "MOD 版还没有安装完成。可以重新打开系统安装界面。",
                        this::requestInstallPermissionOrInstall);
            }
            return;
        }
        if (requestCode == REQUEST_UNINSTALL_FOR_OFFICIAL_UPDATE) {
            if (isGameInstalled()) {
                showRetryDialog(
                        "尚未完成卸载",
                        "需要先卸载当前 MOD 版，DMM GAMES STORE 才能安装官方新版。",
                        () -> launchUninstaller(REQUEST_UNINSTALL_FOR_OFFICIAL_UPDATE));
            } else {
                showOfficialInstallStep();
            }
            return;
        }
        if (requestCode == REQUEST_UNINSTALL_UPDATED_OFFICIAL) {
            if (isGameInstalled()) {
                showRetryDialog(
                        "尚未完成卸载",
                        "需要先卸载刚安装的官方版，才能安装重新制作的 MOD 版。",
                        () -> launchUninstaller(REQUEST_UNINSTALL_UPDATED_OFFICIAL));
            } else {
                requestInstallPermissionOrInstall();
            }
            return;
        }
        if (requestCode == REQUEST_INSTALL_UPDATER) {
            waitingForUpdaterInstaller = false;
            updaterUpdateButton.setEnabled(true);
            status.setText("如果没有完成更新器安装，可以再次点击更新按钮。");
            return;
        }
        if (requestCode == REQUEST_OPEN_OFFICIAL_APK && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri == null) {
                showError("没有读取到安装包", new IllegalStateException("请重新选择官方 APK"));
                return;
            }
            incomingIntent = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            beginDiscovery();
        }
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private View buildLayout() {
        int padding = dp(20);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(padding, dp(18), padding, dp(32));
        body.setBackgroundColor(BACKGROUND);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.app_icon);
        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable iconBackground = rounded(Color.WHITE, 18);
        iconBackground.setStroke(dp(2), Color.WHITE);
        icon.setBackground(iconBackground);
        icon.setClipToOutline(true);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(68), dp(68));
        iconParams.setMarginEnd(dp(14));
        header.addView(icon, iconParams);

        LinearLayout heading = new LinearLayout(this);
        heading.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("闪耀星骑士 MOD 更新器", 22, DEEP_PURPLE);
        title.setTypeface(null, Typeface.BOLD);
        heading.addView(title);
        TextView subtitle = text("你好，我来帮你准备 MOD。", 15, MUTED);
        subtitle.setPadding(0, dp(4), 0, 0);
        heading.addView(subtitle);
        header.addView(heading, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        body.addView(header, fullWidth());

        TextView intro = text(
                "闪耀星骑士攻击动画替换MOD",
                16,
                TEXT);
        intro.setPadding(0, dp(18), 0, dp(22));
        body.addView(intro);

        body.addView(sectionLabel("现在要做什么"));

        sourceCard = text("正在检测手机中的闪耀星骑士……", 16, TEXT);
        sourceCard.setPadding(dp(18), dp(17), dp(18), dp(17));
        sourceCard.setBackground(rounded(Color.WHITE, 16));
        sourceCard.setElevation(dp(2));
        body.addView(sourceCard, fullWidth());

        findButton = primaryButton("检测闪耀星骑士");
        body.addView(findButton, spaced(14));

        patchButton = primaryButton("制作并安装 MOD");
        patchButton.setEnabled(false);
        body.addView(patchButton, spaced(10));

        Button storeButton = secondaryButton("打开 DMM GAMES STORE");
        storeButton.setOnClickListener(view -> openDmmStore());
        body.addView(storeButton, spaced(10));

        selectApkButton = secondaryButton("选择官方 APK（备用）");
        selectApkButton.setOnClickListener(view -> openOfficialApk());
        body.addView(selectApkButton, spaced(10));

        progress = new ProgressBar(this);
        progress.setIndeterminate(true);
        progress.setIndeterminateTintList(ColorStateList.valueOf(PURPLE));
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(dp(38), dp(38));
        progressParams.gravity = Gravity.CENTER_HORIZONTAL;
        progressParams.topMargin = dp(16);
        body.addView(progress, progressParams);

        status = text("准备好了以后，按上面的按钮就行。剩下的步骤我会逐一提示你。", 14, MUTED);
        status.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable statusBackground = rounded(Color.rgb(241, 237, 248), 14);
        status.setBackground(statusBackground);
        body.addView(status, spaced(16));

        updaterUpdateButton = secondaryButton("正在检查更新器版本……");
        updaterUpdateButton.setEnabled(false);
        body.addView(updaterUpdateButton, spaced(10));

        body.addView(sectionLabel("首次使用前请留意"), spaced(24));
        TextView firstUse = text(
                "首次切换为 MOD 版需要重新安装游戏，并重新下载游戏资源。"
                        + "请确认游戏账号能够正常登录。",
                14,
                MUTED);
        firstUse.setPadding(dp(16), dp(15), dp(16), dp(15));
        GradientDrawable noticeBackground = rounded(Color.rgb(255, 250, 237), 14);
        noticeBackground.setStroke(dp(1), Color.rgb(232, 210, 153));
        firstUse.setBackground(noticeBackground);
        body.addView(firstUse, fullWidth());

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(body);
        return scroll;
    }

    private void beginDiscovery() {
        findButton.setText("重新检测游戏");
        findButton.setOnClickListener(view -> beginDiscovery());
        setBusy(true, "正在检测手机中的闪耀星骑士……");
        Intent intent = incomingIntent;
        incomingIntent = null;
        executor.execute(() -> {
            try {
                List<ApkCandidate> candidates = new GameSourceDiscovery(this).discover(intent);
                runOnUiThread(() -> showCandidates(candidates));
            } catch (Exception error) {
                runOnUiThread(() -> showError("检查失败", error));
            }
        });
    }

    private void showCandidates(List<ApkCandidate> candidates) {
        setBusy(false, "");
        if (applyPendingInstallState(candidates)) {
            return;
        }
        if (candidates.isEmpty()) {
            selected = null;
            patchButton.setEnabled(false);
            if (officialUpdate.isActive()) {
                showWaitingForOfficialInstall();
            } else {
                sourceCard.setText("未检测到闪耀星骑士官方版。\n\n"
                        + "请先通过 DMM GAMES STORE 安装游戏。安装完成后，返回本更新器即可。");
                status.setText("返回后会自动检测，也可以点击“重新检测游戏”。");
            }
            return;
        }
        selected = candidates.get(0);
        if (officialUpdate.isActive()) {
            if (selected.alreadyPatched) {
                if (officialUpdate.isWaitingForRestore()) {
                    sourceCard.setText("✓ MOD 更新已经安装\n\n"
                            + "还差最后一步：把先前移动的游戏资源移回原处。");
                    findButton.setText("重新检测游戏");
                    findButton.setOnClickListener(view -> beginDiscovery());
                    patchButton.setText("查看资源恢复步骤");
                    patchButton.setOnClickListener(view -> finishOfficialUpdate());
                    patchButton.setEnabled(true);
                    status.setText("资源移回前请不要启动游戏。");
                } else {
                    sourceCard.setText("✓ 当前 MOD 版仍在手机中\n\n"
                            + "下一步需要先卸载它，再由 DMM GAMES STORE 安装官方新版。");
                    findButton.setText("继续官方更新");
                    findButton.setOnClickListener(view ->
                            launchUninstaller(REQUEST_UNINSTALL_FOR_OFFICIAL_UPDATE));
                    patchButton.setText("继续官方更新");
                    patchButton.setOnClickListener(view ->
                            launchUninstaller(REQUEST_UNINSTALL_FOR_OFFICIAL_UPDATE));
                    patchButton.setEnabled(true);
                    status.setText("更新流程已经保存。中途退出更新器也可以回来继续。");
                }
            } else {
                sourceCard.setText("✓ 已找到官方新版\n\n版本　" + selected.versionName
                        + "（" + selected.versionCode + "）\n状态　可以重新制作 MOD");
                findButton.setText("重新检测游戏");
                findButton.setOnClickListener(view -> beginDiscovery());
                patchButton.setText("制作并安装游戏更新");
                patchButton.setOnClickListener(view -> beginPatch());
                patchButton.setEnabled(true);
                status.setText("点击上面的按钮。制作完成后，我会继续引导你安装 MOD 版。");
            }
            return;
        }
        if (selected.alreadyPatched) {
            sourceCard.setText("✓ MOD 版已经安装\n\n版本　" + selected.versionName
                    + "（" + selected.versionCode + "）\n状态　可以开始游戏");
            findButton.setText("游戏提示更新时点这里");
            findButton.setOnClickListener(view -> showOfficialUpdateGuide());
            patchButton.setText("打开闪耀星骑士");
            patchButton.setOnClickListener(view -> openGame());
            patchButton.setEnabled(true);
            status.setText("游戏提示必须更新时，点击上面的按钮。按提示安装官方新版后，"
                    + "更新器会重新制作并安装 MOD。");
            return;
        }
        sourceCard.setText("✓ 已找到闪耀星骑士官方版\n\n版本　" + selected.versionName
                + "（" + selected.versionCode + "）\n状态　可以制作 MOD");
        patchButton.setText("制作并安装 MOD");
        patchButton.setOnClickListener(view -> beginPatch());
        patchButton.setEnabled(true);
        boolean updatingInstalledMod = false;
        for (ApkCandidate candidate : candidates) {
            if (candidate.alreadyPatched) {
                updatingInstalledMod = true;
                break;
            }
        }
        if (updatingInstalledMod) {
            patchButton.setText("制作并安装游戏更新");
            status.setText("已找到可用的官方安装包。点击上面的按钮即可更新 MOD，"
                    + "现有游戏数据会继续保留。");
        } else {
            status.setText(candidates.size() > 1
                    ? "还找到了 " + (candidates.size() - 1)
                            + " 个旧版本，我已经替你选好了最新的一份。"
                    : "包名、版本和官方签名都已检查完成。现在可以制作 MOD。");
        }
    }

    private void beginUpdaterCheck() {
        availableUpdaterRelease = null;
        updaterUpdateButton.setEnabled(false);
        updaterUpdateButton.setText("正在检查更新器版本……");
        executor.execute(() -> {
            try {
                UpdaterReleaseRepository.ReleaseInfo release =
                        new UpdaterReleaseRepository(this).findNewer(BuildConfig.VERSION_NAME);
                runOnUiThread(() -> showUpdaterRelease(release));
            } catch (Exception error) {
                runOnUiThread(() -> {
                    updaterUpdateButton.setText("检查更新器版本");
                    updaterUpdateButton.setEnabled(true);
                    updaterUpdateButton.setOnClickListener(view -> beginUpdaterCheck());
                });
            }
        });
    }

    private void showUpdaterRelease(UpdaterReleaseRepository.ReleaseInfo release) {
        availableUpdaterRelease = release;
        if (release == null) {
            updaterUpdateButton.setText("更新器已是最新版 " + BuildConfig.VERSION_NAME);
            updaterUpdateButton.setEnabled(false);
            return;
        }
        updaterUpdateButton.setText("更新 MOD 更新器到 " + release.version);
        updaterUpdateButton.setEnabled(true);
        updaterUpdateButton.setOnClickListener(view -> beginUpdaterDownload());
    }

    private void beginUpdaterDownload() {
        UpdaterReleaseRepository.ReleaseInfo release = availableUpdaterRelease;
        if (release == null) {
            beginUpdaterCheck();
            return;
        }
        updaterUpdateButton.setEnabled(false);
        updaterUpdateButton.setText("正在下载更新器……");
        executor.execute(() -> {
            try {
                File apk = new UpdaterReleaseRepository(this).downloadAndVerify(
                        release, message -> runOnUiThread(() -> status.setText(message)));
                runOnUiThread(() -> offerUpdaterInstall(apk));
            } catch (Exception error) {
                runOnUiThread(() -> {
                    updaterUpdateButton.setEnabled(true);
                    updaterUpdateButton.setText("重新下载更新器 " + release.version);
                    showError("更新器下载失败", error);
                });
            }
        });
    }

    private void offerUpdaterInstall(File apk) {
        pendingUpdaterApk = apk;
        updaterUpdateButton.setText("安装新版 MOD 更新器");
        if (!InstallLauncher.canInstall(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("还差一个安装权限")
                    .setMessage("请允许本更新器安装应用。开启后返回这里，更新会自动继续。")
                    .setPositiveButton("去开启", (dialog, which) -> {
                        waitingForUpdaterInstallPermission = true;
                        InstallLauncher.openPermission(this);
                    })
                    .setNegativeButton("暂时不", null)
                    .show();
            return;
        }
        launchUpdaterInstaller();
    }

    private void launchUpdaterInstaller() {
        if (pendingUpdaterApk == null || !pendingUpdaterApk.isFile()) {
            showError("无法更新", new IllegalStateException("请重新下载新版更新器"));
            return;
        }
        waitingForUpdaterInstaller = true;
        status.setText("请在系统安装界面确认覆盖安装新版 MOD 更新器。");
        InstallLauncher.install(this, pendingUpdaterApk, REQUEST_INSTALL_UPDATER);
    }

    private void beginPatch() {
        ApkCandidate source = selected;
        if (source == null) {
            return;
        }
        setBusy(true, "正在准备 MOD，请稍等一下……");
        executor.execute(() -> {
            try {
                ApkPatchEngine.PatchResult result = new ApkPatchEngine(this).patch(
                        source, message -> runOnUiThread(() -> status.setText(message)));
                runOnUiThread(() -> offerInstall(result));
            } catch (Exception error) {
                runOnUiThread(() -> showError("制作失败", error));
            }
        });
    }

    private void offerInstall(ApkPatchEngine.PatchResult result) {
        try {
            savePendingInstall(result);
        } catch (Exception error) {
            showError("无法保存 MOD 安装包", error);
            return;
        }
        setBusy(false, "MOD 版已经准备完成，请继续安装。");
        try {
            String installedSigner = ApkInspector.installedSigner(
                    this, ApkInspector.OFFICIAL_PACKAGE);
            if (!installedSigner.equals(result.signerSha256)) {
                if (officialUpdate.isActive()) {
                    confirmUpdatedOfficialInstall();
                } else {
                    confirmFirstInstall();
                }
                return;
            }
        } catch (Exception ignored) {
            // No installed game: proceed with a normal system installation.
        }
        requestInstallPermissionOrInstall();
    }

    private void confirmFirstInstall() {
        new AlertDialog.Builder(this)
                .setTitle("准备安装 MOD 版")
                .setMessage("接下来系统会先卸载官方版，然后安装 MOD 版。\n\n"
                        + "游戏资源需要重新下载，请确认游戏账号能够正常登录。")
                .setPositiveButton("继续", (dialog, which) -> launchUninstaller())
                .setNegativeButton("暂时不", null)
                .show();
    }

    private void launchUninstaller() {
        launchUninstaller(REQUEST_UNINSTALL_GAME);
    }

    private void launchUninstaller(int requestCode) {
        Intent uninstall = new Intent(
                Intent.ACTION_UNINSTALL_PACKAGE,
                Uri.parse("package:" + ApkInspector.OFFICIAL_PACKAGE))
                .putExtra(Intent.EXTRA_RETURN_RESULT, true);
        startActivityForResult(uninstall, requestCode);
    }

    private void requestInstallPermissionOrInstall() {
        if (!hasPendingInstall()) {
            showError("无法继续安装", new IllegalStateException("请重新制作 MOD"));
            return;
        }
        if (!InstallLauncher.canInstall(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("还差一个安装权限")
                    .setMessage("请允许本更新器安装应用。开启后返回这里，安装会自动继续。")
                    .setPositiveButton("去开启", (dialog, which) -> {
                        waitingForInstallPermission = true;
                        InstallLauncher.openPermission(this);
                    })
                    .setNegativeButton("暂时不", null)
                    .show();
            return;
        }
        launchPendingInstaller();
    }

    private void launchPendingInstaller() {
        if (!hasPendingInstall()) {
            showError("无法继续安装", new IllegalStateException("请重新制作 MOD"));
            return;
        }
        waitingForInstaller = true;
        status.setText("请在系统安装界面确认安装 MOD 版。");
        InstallLauncher.install(this, pendingApk, REQUEST_INSTALL_GAME);
    }

    private void finishInstallation() {
        clearPendingInstall();
        if (officialUpdate.isActive()) {
            finishOfficialUpdate();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("安装完成")
                .setMessage("MOD 版已经安装完成。接下来打开游戏，并按游戏提示完成资源下载。")
                .setPositiveButton("打开游戏", (dialog, which) -> openGame())
                .setNegativeButton("稍后再说", (dialog, which) -> beginDiscovery())
                .show();
        beginDiscovery();
    }

    private boolean applyPendingInstallState(List<ApkCandidate> candidates) {
        if (!hasPendingInstall()) {
            return false;
        }
        if (isPendingInstallCompleted()) {
            clearPendingInstall();
            if (officialUpdate.isActive()) {
                finishOfficialUpdate();
                return true;
            }
            return false;
        }
        selected = candidates.isEmpty() ? null : candidates.get(0);
        sourceCard.setText(isGameInstalled()
                ? "✓ MOD 版已经准备完成\n\n下一步需要重新安装游戏。"
                : "✓ MOD 版已经准备完成\n\n可以继续安装 MOD 版。");
        patchButton.setText("继续安装 MOD");
        patchButton.setOnClickListener(view -> {
            if (isGameInstalled()) {
                if (officialUpdate.isActive()) {
                    confirmUpdatedOfficialInstall();
                } else {
                    confirmFirstInstall();
                }
            } else {
                requestInstallPermissionOrInstall();
            }
        });
        patchButton.setEnabled(true);
        status.setText("点击“继续安装 MOD”，然后按照系统提示操作。");
        return true;
    }

    private void savePendingInstall(ApkPatchEngine.PatchResult result) throws Exception {
        File directory = new File(getFilesDir(), "pending-install");
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IllegalStateException("无法创建安装包保存目录");
        }
        File durableApk = new File(directory, "TskSkinSwap-current.apk");
        Files.move(
                result.apk.toPath(),
                durableApk.toPath(),
                StandardCopyOption.REPLACE_EXISTING);
        pendingApk = durableApk;
        pendingSigner = result.signerSha256;
        boolean saved = getSharedPreferences(WORKFLOW_PREFS, MODE_PRIVATE)
                .edit()
                .putString(PENDING_APK, pendingApk.getAbsolutePath())
                .putString(PENDING_SIGNER, pendingSigner)
                .putLong(PENDING_VERSION, result.identity.versionCode)
                .putString(PENDING_PATCH_ID, result.identity.patchId)
                .commit();
        if (!saved) {
            throw new IllegalStateException("无法保存安装进度");
        }
        pendingVersion = result.identity.versionCode;
        pendingPatchId = result.identity.patchId;
    }

    private void restorePendingInstall() {
        SharedPreferences preferences = getSharedPreferences(WORKFLOW_PREFS, MODE_PRIVATE);
        String path = preferences.getString(PENDING_APK, "");
        pendingSigner = preferences.getString(PENDING_SIGNER, "");
        pendingVersion = preferences.getLong(PENDING_VERSION, -1);
        pendingPatchId = preferences.getString(PENDING_PATCH_ID, "");
        pendingApk = path.isEmpty() ? null : new File(path);
        if (!hasPendingInstall()) {
            recoverPendingInstall();
        }
        if (!hasPendingInstall()) {
            clearPendingInstall();
        }
    }

    private void recoverPendingInstall() {
        File durableApk = new File(getFilesDir(), "pending-install/TskSkinSwap-current.apk");
        File candidateFile = durableApk.isFile() ? durableApk : newestLegacyPendingApk();
        if (candidateFile == null) {
            return;
        }
        try {
            ApkCandidate candidate = ApkInspector.inspect(
                    this, candidateFile, "等待安装的 MOD", false);
            String expectedSigner = SigningKey.obtain(this).digest();
            if (!candidate.alreadyPatched
                    || candidate.patchId == null
                    || candidate.patchId.isEmpty()
                    || !expectedSigner.equals(candidate.signerSha256)) {
                return;
            }
            File directory = durableApk.getParentFile();
            if (directory != null && !directory.isDirectory() && !directory.mkdirs()) {
                return;
            }
            if (!candidateFile.equals(durableApk)) {
                Files.move(
                        candidateFile.toPath(),
                        durableApk.toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
            }
            pendingApk = durableApk;
            pendingSigner = candidate.signerSha256;
            pendingVersion = candidate.versionCode;
            pendingPatchId = candidate.patchId;
            getSharedPreferences(WORKFLOW_PREFS, MODE_PRIVATE)
                    .edit()
                    .putString(PENDING_APK, pendingApk.getAbsolutePath())
                    .putString(PENDING_SIGNER, pendingSigner)
                    .putLong(PENDING_VERSION, pendingVersion)
                    .putString(PENDING_PATCH_ID, pendingPatchId)
                    .commit();
        } catch (Exception ignored) {
            // A partial or stale file is ignored; the user can make the MOD again.
        }
    }

    private File newestLegacyPendingApk() {
        File directory = new File(getCacheDir(), "patched");
        File[] files = directory.listFiles((parent, name) ->
                name.startsWith("TskSkinSwap-") && name.endsWith(".apk"));
        if (files == null || files.length == 0) {
            return null;
        }
        File newest = files[0];
        for (int index = 1; index < files.length; index++) {
            if (files[index].lastModified() > newest.lastModified()) {
                newest = files[index];
            }
        }
        return newest;
    }

    private boolean hasPendingInstall() {
        return pendingApk != null
                && pendingApk.isFile()
                && pendingSigner != null
                && !pendingSigner.isEmpty()
                && pendingVersion >= 0
                && pendingPatchId != null
                && !pendingPatchId.isEmpty();
    }

    private void clearPendingInstall() {
        getSharedPreferences(WORKFLOW_PREFS, MODE_PRIVATE).edit().clear().apply();
        if (pendingApk != null
                && pendingApk.getAbsolutePath().startsWith(getFilesDir().getAbsolutePath())) {
            pendingApk.delete();
        }
        pendingApk = null;
        pendingSigner = null;
        pendingVersion = -1;
        pendingPatchId = null;
        waitingForInstallPermission = false;
        waitingForInstaller = false;
    }

    private boolean isGameInstalled() {
        try {
            ApkInspector.installedSigner(this, ApkInspector.OFFICIAL_PACKAGE);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isPendingInstallCompleted() {
        if (!hasPendingInstall()) {
            return false;
        }
        try {
            android.content.pm.ApplicationInfo app = getPackageManager().getApplicationInfo(
                    ApkInspector.OFFICIAL_PACKAGE, 0);
            ApkCandidate installed = ApkInspector.inspect(
                    this, new File(app.sourceDir), "已安装的 MOD", true);
            return pendingSigner.equals(installed.signerSha256)
                    && pendingVersion == installed.versionCode
                    && pendingPatchId.equals(installed.patchId);
        } catch (Exception ignored) {
            return false;
        }
    }

    private void showRetryDialog(String title, String message, Runnable retry) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("重试", (dialog, which) -> retry.run())
                .setNegativeButton("暂时不", null)
                .show();
        beginDiscovery();
    }

    private void openGame() {
        Intent launch = getPackageManager().getLaunchIntentForPackage(ApkInspector.OFFICIAL_PACKAGE);
        if (launch == null) {
            showError("无法打开游戏", new IllegalStateException("请先完成 MOD 版安装"));
            return;
        }
        startActivity(launch);
    }

    private void openDmmStore() {
        Intent launch = getPackageManager().getLaunchIntentForPackage("com.dmm.app.store");
        if (launch != null) {
            startActivity(launch);
            return;
        }
        startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://games.dmm.com/store/download")));
    }

    private void showOfficialUpdateGuide() {
        new AlertDialog.Builder(this)
                .setTitle("准备官方更新")
                .setMessage("官方版和 MOD 版的签名不同，不能直接覆盖安装。更新器会按顺序带你完成：\n\n"
                        + "1. 卸载当前 MOD 版\n"
                        + "2. 通过 DMM GAMES STORE 安装官方新版\n"
                        + "3. 重新制作并安装 MOD\n\n"
                        + "直接更新最稳妥，但游戏资源需要重新下载。")
                .setPositiveButton("直接更新", (dialog, which) -> startOfficialUpdate(false))
                .setNeutralButton("保留资源方法", (dialog, which) -> showManualBackupGuide())
                .setNegativeButton("暂时不", null)
                .show();
    }

    private void showManualBackupGuide() {
        new AlertDialog.Builder(this)
                .setTitle("可选：先移动游戏资源")
                .setMessage("如果你的文件管理器能够访问 Android/data，可以在卸载前把整个文件夹移动出去：\n\n"
                        + "从：\n" + OfficialUpdateWorkflow.GAME_DATA_PATH + "\n\n"
                        + "移动到：\n" + OfficialUpdateWorkflow.BACKUP_PATH + "\n\n"
                        + "请使用“移动”，不要复制。MOD 安装完成后，更新器会提醒你移回原处。"
                        + "如果无法访问该目录，选择直接更新即可。")
                .setPositiveButton("已经移动，继续", (dialog, which) -> startOfficialUpdate(true))
                .setNeutralButton("改为直接更新", (dialog, which) -> startOfficialUpdate(false))
                .setNegativeButton("暂时不", null)
                .show();
    }

    private void startOfficialUpdate(boolean manualBackup) {
        officialUpdate.begin(manualBackup);
        launchUninstaller(REQUEST_UNINSTALL_FOR_OFFICIAL_UPDATE);
    }

    private void showOfficialInstallStep() {
        sourceCard.setText("✓ 当前 MOD 版已卸载\n\n下一步请在 DMM GAMES STORE 安装闪耀星骑士官方新版。");
        status.setText("官方新版安装完成后，返回本更新器。我会自动继续。");
        new AlertDialog.Builder(this)
                .setTitle("现在安装官方新版")
                .setMessage("接下来会打开 DMM GAMES STORE。请安装闪耀星骑士官方新版。\n\n"
                        + "看到手机桌面出现游戏图标后，回到 MOD 更新器。请先不要启动游戏。")
                .setPositiveButton("打开 DMM GAMES STORE", (dialog, which) -> openDmmStore())
                .setNegativeButton("稍后再说", null)
                .show();
    }

    private void showWaitingForOfficialInstall() {
        sourceCard.setText("正在等待官方新版\n\n请通过 DMM GAMES STORE 安装闪耀星骑士。"
                + "安装完成后返回这里。");
        findButton.setText("重新检测游戏");
        findButton.setOnClickListener(view -> beginDiscovery());
        patchButton.setText("打开 DMM GAMES STORE");
        patchButton.setOnClickListener(view -> openDmmStore());
        patchButton.setEnabled(true);
        status.setText("更新流程已经保存。请先不要启动刚安装的官方版。");
    }

    private void confirmUpdatedOfficialInstall() {
        new AlertDialog.Builder(this)
                .setTitle("重新安装 MOD 版")
                .setMessage("MOD 已经制作完成。接下来需要卸载刚安装的官方版，再安装 MOD 版。\n\n"
                        + "请按系统提示完成两步操作。")
                .setPositiveButton("继续", (dialog, which) ->
                        launchUninstaller(REQUEST_UNINSTALL_UPDATED_OFFICIAL))
                .setNegativeButton("暂时不", null)
                .show();
    }

    private void finishOfficialUpdate() {
        if (officialUpdate.usesManualBackup()) {
            officialUpdate.markWaitingForRestore();
            new AlertDialog.Builder(this)
                    .setTitle("MOD 更新完成")
                    .setMessage("先不要打开游戏。请用文件管理器把先前移动的文件夹移回：\n\n"
                            + "从：\n" + OfficialUpdateWorkflow.BACKUP_PATH + "\n\n"
                            + "移回：\n" + OfficialUpdateWorkflow.GAME_DATA_PATH
                            + "\n\n移动完成后，再点击下面的按钮。")
                    .setPositiveButton("已经移回，打开游戏", (dialog, which) -> {
                        officialUpdate.complete();
                        openGame();
                    })
                    .setNegativeButton("稍后再说", null)
                    .show();
        } else {
            officialUpdate.complete();
            new AlertDialog.Builder(this)
                    .setTitle("MOD 更新完成")
                    .setMessage("现在可以打开游戏，并按游戏提示完成资源下载。")
                    .setPositiveButton("打开游戏", (dialog, which) -> openGame())
                    .setNegativeButton("稍后再说", (dialog, which) -> beginDiscovery())
                    .show();
        }
    }

    private void openOfficialApk() {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/vnd.android.package-archive");
        try {
            startActivityForResult(picker, REQUEST_OPEN_OFFICIAL_APK);
        } catch (Exception error) {
            showError("无法打开文件选择界面", error);
        }
    }

    private void showError(String title, Throwable error) {
        setBusy(false, title + "：" + readableMessage(error));
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(readableMessage(error))
                .setPositiveButton("确定", null)
                .show();
    }

    private String readableMessage(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }

    private void setBusy(boolean busy, String message) {
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        findButton.setEnabled(!busy);
        selectApkButton.setEnabled(!busy);
        patchButton.setEnabled(!busy && (selected != null || hasPendingInstall()));
        if (!message.isEmpty()) {
            status.setText(message);
        }
    }

    private Button primaryButton(String label) {
        Button button = baseButton(label);
        int[][] states = new int[][] {
                new int[] {-android.R.attr.state_enabled},
                new int[] {}
        };
        button.setTextColor(new ColorStateList(states, new int[] {
                Color.rgb(155, 149, 164), Color.WHITE
        }));
        button.setBackgroundTintList(new ColorStateList(states, new int[] {
                Color.rgb(231, 227, 236), PURPLE
        }));
        return button;
    }

    private Button secondaryButton(String label) {
        Button button = baseButton(label);
        button.setTextColor(PURPLE);
        button.setBackgroundTintList(ColorStateList.valueOf(Color.rgb(238, 233, 248)));
        return button;
    }

    private Button baseButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(16);
        button.setTypeface(null, Typeface.BOLD);
        button.setAllCaps(false);
        button.setMinHeight(dp(54));
        button.setGravity(Gravity.CENTER);
        return button;
    }

    private TextView sectionLabel(String value) {
        TextView label = text(value, 14, MUTED);
        label.setTypeface(null, Typeface.BOLD);
        label.setPadding(dp(2), 0, 0, dp(9));
        return label;
    }

    private TextView text(String value, int size, int color) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setLineSpacing(dp(2), 1.12f);
        return text;
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private LinearLayout.LayoutParams fullWidth() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams spaced(int topMargin) {
        LinearLayout.LayoutParams params = fullWidth();
        params.topMargin = dp(topMargin);
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
