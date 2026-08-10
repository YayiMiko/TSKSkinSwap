package io.github.yayimiko.tskskinswap.updater;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private TextView sourceCard;
    private TextView status;
    private Button findButton;
    private Button patchButton;
    private ProgressBar progress;
    private ApkCandidate selected;
    private Intent incomingIntent;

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
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private View buildLayout() {
        int padding = dp(20);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(padding, padding, padding, padding);
        body.setBackgroundColor(Color.rgb(247, 244, 252));

        TextView title = text("闪耀星骑士 MOD 更新器", 24, Color.rgb(55, 38, 89));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        body.addView(title);

        TextView intro = text(
                "自动寻找官方安装包，制作只替换“通常攻击 2”的 MOD 版本。"
                        + "不需要在文件管理器里寻找路径。",
                16,
                Color.DKGRAY);
        intro.setPadding(0, dp(8), 0, dp(18));
        body.addView(intro);

        sourceCard = text("正在检查……", 17, Color.rgb(45, 34, 69));
        sourceCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        sourceCard.setBackgroundColor(Color.WHITE);
        body.addView(sourceCard, fullWidth());

        findButton = button("检查官方安装包");
        body.addView(findButton, spaced());

        patchButton = button("制作并安装 MOD");
        patchButton.setEnabled(false);
        body.addView(patchButton, spaced());

        Button storeButton = button("打开 DMM GAMES STORE");
        storeButton.setOnClickListener(view -> openDmmStore());
        body.addView(storeButton, spaced());

        progress = new ProgressBar(this);
        progress.setIndeterminate(true);
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(dp(42), dp(42));
        progressParams.gravity = Gravity.CENTER_HORIZONTAL;
        progressParams.topMargin = dp(16);
        body.addView(progress, progressParams);

        status = text(
                "首次从官方版迁移时，官方签名与 MOD 签名不同。当前测试版不会自动卸载游戏；"
                        + "后续会提供一次性的安全迁移流程。",
                14,
                Color.GRAY);
        status.setPadding(0, dp(16), 0, dp(20));
        body.addView(status);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        return scroll;
    }

    private void beginDiscovery() {
        if (!Environment.isExternalStorageManager()) {
            selected = null;
            patchButton.setEnabled(false);
            sourceCard.setText("需要一次“所有文件访问权限”，才能自动检查 Download 目录。\n"
                    + "点击下方按钮后，请允许本更新器访问文件。");
            findButton.setText("允许自动查找安装包");
            findButton.setOnClickListener(view -> {
                Intent permission = new Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(permission);
            });
            return;
        }
        findButton.setText("重新检查");
        findButton.setOnClickListener(view -> beginDiscovery());
        setBusy(true, "正在自动检查已安装版本和 Download 目录……");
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
            sourceCard.setText("没有找到可信的官方安装包。\n\n"
                    + "请先在 DMM GAMES STORE 完成游戏下载。下载完成后回到这里点“重新检查”；"
                    + "也可以在下载完成通知中选择“用闪耀星骑士 MOD 更新器打开”。");
            return;
        }
        selected = candidates.get(0);
        String state = selected.alreadyPatched ? "已是本更新器处理的版本" : "官方签名验证通过";
        sourceCard.setText("已找到闪耀星骑士\n\n版本：" + selected.versionName
                + "（" + selected.versionCode + "）\n来源：" + selected.label
                + "\n状态：" + state);
        patchButton.setEnabled(!selected.alreadyPatched);
        status.setText(candidates.size() > 1
                ? "另外找到 " + (candidates.size() - 1) + " 个较旧候选，已自动选择版本最高的一份。"
                : "已自动完成包名、版本和官方签名检查。");
    }

    private void beginPatch() {
        ApkCandidate source = selected;
        if (source == null) {
            return;
        }
        setBusy(true, "准备运行组件……");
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
        setBusy(false, "MOD 安装包已制作并验证完成。");
        try {
            String installedSigner = ApkInspector.installedSigner(
                    this, ApkInspector.OFFICIAL_PACKAGE);
            if (!installedSigner.equals(result.signerSha256)) {
                new AlertDialog.Builder(this)
                        .setTitle("需要首次迁移")
                        .setMessage("手机中仍是官方签名版本，Android 不允许直接覆盖。"
                                + "为了避免误删约 6GB 游戏数据，本测试版不会自动卸载。\n\n"
                                + "安装包已经制作成功；请等待后续的一次性安全迁移功能。")
                        .setPositiveButton("知道了", null)
                        .show();
                return;
            }
        } catch (Exception ignored) {
            // No installed game: proceed with a normal system installation.
        }
        if (!InstallLauncher.canInstall(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("请允许安装应用")
                    .setMessage("接下来请允许“安装未知应用”，返回后再点一次“制作并安装 MOD”。")
                    .setPositiveButton("去设置", (dialog, which) -> InstallLauncher.openPermission(this))
                    .setNegativeButton("取消", null)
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

    private Button button(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(16);
        button.setAllCaps(false);
        button.setMinHeight(dp(52));
        return button;
    }

    private TextView text(String value, int size, int color) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setLineSpacing(0, 1.15f);
        return text;
    }

    private LinearLayout.LayoutParams fullWidth() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams spaced() {
        LinearLayout.LayoutParams params = fullWidth();
        params.topMargin = dp(12);
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
