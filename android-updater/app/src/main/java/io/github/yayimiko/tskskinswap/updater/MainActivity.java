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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int REQUEST_UNINSTALL_GAME = 1001;
    private static final int REQUEST_INSTALL_GAME = 1002;
    private static final String WORKFLOW_PREFS = "install-workflow";
    private static final String PENDING_APK = "pending-apk";
    private static final String PENDING_SIGNER = "pending-signer";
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
    private ProgressBar progress;
    private ApkCandidate selected;
    private Intent incomingIntent;
    private File pendingApk;
    private String pendingSigner;
    private boolean waitingForInstallPermission;
    private boolean waitingForInstaller;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        incomingIntent = getIntent();
        setContentView(buildLayout());
        restorePendingInstall();
        findButton.setOnClickListener(view -> beginDiscovery());
        patchButton.setOnClickListener(view -> beginPatch());
        beginDiscovery();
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
        if (waitingForInstallPermission && InstallLauncher.canInstall(this)) {
            waitingForInstallPermission = false;
            launchPendingInstaller();
            return;
        }
        if (waitingForInstaller && isInstalledWithSigner(pendingSigner)) {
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
            if (isInstalledWithSigner(pendingSigner)) {
                finishInstallation();
            } else {
                showRetryDialog(
                        "尚未完成安装",
                        "MOD 版还没有安装完成。可以重新打开系统安装界面。",
                        this::requestInstallPermissionOrInstall);
            }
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
            sourceCard.setText("未检测到闪耀星骑士官方版。\n\n"
                    + "请先通过 DMM GAMES STORE 安装游戏。安装完成后，返回本更新器即可。");
            status.setText("返回后会自动检测，也可以点击“重新检测游戏”。");
            return;
        }
        selected = candidates.get(0);
        if (selected.alreadyPatched) {
            sourceCard.setText("✓ MOD 版已经安装\n\n版本　" + selected.versionName
                    + "（" + selected.versionCode + "）\n状态　可以开始游戏");
            findButton.setText("更新 MOD");
            findButton.setOnClickListener(view -> beginPatch());
            patchButton.setText("打开闪耀星骑士");
            patchButton.setOnClickListener(view -> openGame());
            patchButton.setEnabled(true);
            status.setText("以后下载并覆盖安装新版更新器后，点“更新 MOD”即可更新游戏。");
            return;
        }
        sourceCard.setText("✓ 已找到闪耀星骑士官方版\n\n版本　" + selected.versionName
                + "（" + selected.versionCode + "）\n状态　可以制作 MOD");
        patchButton.setText("制作并安装 MOD");
        patchButton.setOnClickListener(view -> beginPatch());
        patchButton.setEnabled(true);
        status.setText(candidates.size() > 1
                ? "还找到了 " + (candidates.size() - 1) + " 个旧版本，我已经替你选好了最新的一份。"
                : "包名、版本和官方签名都已检查完成。现在可以制作 MOD。" );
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
        savePendingInstall(result);
        setBusy(false, "MOD 版已经准备完成，请继续安装。");
        try {
            String installedSigner = ApkInspector.installedSigner(
                    this, ApkInspector.OFFICIAL_PACKAGE);
            if (!installedSigner.equals(result.signerSha256)) {
                confirmFirstInstall();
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
        Intent uninstall = new Intent(
                Intent.ACTION_UNINSTALL_PACKAGE,
                Uri.parse("package:" + ApkInspector.OFFICIAL_PACKAGE))
                .putExtra(Intent.EXTRA_RETURN_RESULT, true);
        startActivityForResult(uninstall, REQUEST_UNINSTALL_GAME);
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
        if (isInstalledWithSigner(pendingSigner)) {
            clearPendingInstall();
            return false;
        }
        selected = candidates.isEmpty() ? null : candidates.get(0);
        sourceCard.setText(isGameInstalled()
                ? "✓ MOD 版已经准备完成\n\n下一步需要重新安装游戏。"
                : "✓ MOD 版已经准备完成\n\n可以继续安装 MOD 版。");
        patchButton.setText("继续安装 MOD");
        patchButton.setOnClickListener(view -> {
            if (isGameInstalled()) {
                confirmFirstInstall();
            } else {
                requestInstallPermissionOrInstall();
            }
        });
        patchButton.setEnabled(true);
        status.setText("点击“继续安装 MOD”，然后按照系统提示操作。");
        return true;
    }

    private void savePendingInstall(ApkPatchEngine.PatchResult result) {
        pendingApk = result.apk;
        pendingSigner = result.signerSha256;
        getSharedPreferences(WORKFLOW_PREFS, MODE_PRIVATE)
                .edit()
                .putString(PENDING_APK, pendingApk.getAbsolutePath())
                .putString(PENDING_SIGNER, pendingSigner)
                .apply();
    }

    private void restorePendingInstall() {
        SharedPreferences preferences = getSharedPreferences(WORKFLOW_PREFS, MODE_PRIVATE);
        String path = preferences.getString(PENDING_APK, "");
        pendingSigner = preferences.getString(PENDING_SIGNER, "");
        pendingApk = path.isEmpty() ? null : new File(path);
        if (!hasPendingInstall()) {
            clearPendingInstall();
        }
    }

    private boolean hasPendingInstall() {
        return pendingApk != null
                && pendingApk.isFile()
                && pendingSigner != null
                && !pendingSigner.isEmpty();
    }

    private void clearPendingInstall() {
        getSharedPreferences(WORKFLOW_PREFS, MODE_PRIVATE).edit().clear().apply();
        pendingApk = null;
        pendingSigner = null;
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

    private boolean isInstalledWithSigner(String signer) {
        if (signer == null || signer.isEmpty()) {
            return false;
        }
        try {
            return signer.equals(ApkInspector.installedSigner(this, ApkInspector.OFFICIAL_PACKAGE));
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
