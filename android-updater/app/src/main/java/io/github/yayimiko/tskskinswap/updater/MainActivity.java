package io.github.yayimiko.tskskinswap.updater;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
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
    private boolean waitingForStoragePermission;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        incomingIntent = getIntent();
        setContentView(buildLayout());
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
        if (waitingForStoragePermission && Environment.isExternalStorageManager()) {
            waitingForStoragePermission = false;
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
                "闪耀星骑士攻击动画替换 MOD",
                16,
                TEXT);
        intro.setPadding(0, dp(18), 0, dp(22));
        body.addView(intro);

        body.addView(sectionLabel("现在要做什么"));

        sourceCard = text("正在看看手机里有没有官方安装包……", 16, TEXT);
        sourceCard.setPadding(dp(18), dp(17), dp(18), dp(17));
        sourceCard.setBackground(rounded(Color.WHITE, 16));
        sourceCard.setElevation(dp(2));
        body.addView(sourceCard, fullWidth());

        findButton = primaryButton("检测闪耀星骑士");
        body.addView(findButton, spaced(14));

        patchButton = primaryButton("制作并安装 MOD");
        patchButton.setEnabled(false);
        body.addView(patchButton, spaced(10));

        Button storeButton = secondaryButton("还没下载？打开 DMM GAMES STORE");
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
                "第一次从官方版换成 MOD 版时，Android 会要求先卸载官方版。"
                        + "目前这个测试版只负责制作安装包，不会擅自卸载游戏；"
                        + "正式迁移流程完成后，我会在这里一步步带你操作。",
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
        if (!Environment.isExternalStorageManager()) {
            selected = null;
            patchButton.setEnabled(false);
            sourceCard.setText("先允许我检测手机中的闪耀星骑士。\n\n"
                    + "点击“允许自动检测”，在下一页打开本更新器的文件访问权限，然后返回这里。");
            findButton.setText("允许自动检测");
            findButton.setOnClickListener(view -> {
                waitingForStoragePermission = true;
                Intent permission = new Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(permission);
            });
            status.setText("授权完成后会自动返回检测，不需要关闭更新器。");
            return;
        }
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
        if (candidates.isEmpty()) {
            selected = null;
            patchButton.setEnabled(false);
            sourceCard.setText("还没有找到已安装的官方版。\n\n"
                    + "首次使用时，请回到 DMM GAMES STORE，把刚下载好的闪耀星骑士完成安装。"
                    + "看到手机桌面出现游戏图标后，再回到这里点“重新检测游戏”。");
            status.setText("只下载完成还不够。DMM 保存的临时安装包无法由其他应用读取；"
                    + "完成官方版安装后，我就能自动读取，不需要你去文件管理器找 APK。" );
            return;
        }
        selected = candidates.get(0);
        String state = selected.alreadyPatched ? "已经处理过，不需要重复制作" : "检查通过，可以制作 MOD";
        sourceCard.setText("✓ 已找到闪耀星骑士\n\n版本　" + selected.versionName
                + "（" + selected.versionCode + "）\n来源　" + selected.label
                + "\n状态　" + state);
        patchButton.setEnabled(!selected.alreadyPatched);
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
        setBusy(false, "MOD 安装包已经准备好了。");
        try {
            String installedSigner = ApkInspector.installedSigner(
                    this, ApkInspector.OFFICIAL_PACKAGE);
            if (!installedSigner.equals(result.signerSha256)) {
                new AlertDialog.Builder(this)
                        .setTitle("安装包制作完成")
                        .setMessage("手机里目前还是官方版，Android 不允许直接覆盖安装。\n\n"
                                + "为了保护现有游戏数据，这个测试版不会擅自卸载游戏。"
                                + "请等待首次迁移功能完成后，再继续安装。")
                        .setPositiveButton("知道了", null)
                        .show();
                return;
            }
        } catch (Exception ignored) {
            // No installed game: proceed with a normal system installation.
        }
        if (!InstallLauncher.canInstall(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("还差一个安装权限")
                    .setMessage("请在下一页允许本更新器“安装未知应用”。返回后，再点一次“制作并安装 MOD”即可。")
                    .setPositiveButton("去开启", (dialog, which) -> InstallLauncher.openPermission(this))
                    .setNegativeButton("暂时不", null)
                    .show();
            return;
        }
        InstallLauncher.install(this, result.apk);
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
        patchButton.setEnabled(!busy && selected != null && !selected.alreadyPatched);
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
