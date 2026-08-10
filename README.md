# 闪耀星骑士通常攻击演出成人变身动画替换 MOD

本 MOD 会将《闪耀星骑士》中角色发动“通常攻击 2”时出现的角色演出替换为该角色的高画质成人变身动画（R18）。“通常攻击 1”保留游戏原始演出。它不会改变实际攻击动作、伤害或战斗速度。

PC 1.3.0 和 Android 0.5.0 均只替换“通常攻击 2”。首次安装或游戏更新后，个别角色的资源尚未加载时，可先到图鉴播放一次该角色的相关通常攻击动画，等待加载完成后再返回重试。

当前不支持露露（`[炎宿せし宝石] ルルゥ`）。PC 和 Android 版都会跳过该角色，通常攻击时继续使用游戏原始演出。

游戏动画资源不会包含在下载包中。安装工具会根据你的游戏版本获取所需资源，并尽量复用已经下载的内容。

## 选择版本

### PC 版 Release 1.3.0

适用于 Windows PC 版游戏，提供一键安装、更新和卸载。

[下载 PC 版 Release 1.3.0](https://github.com/YayiMiko/TSKSkinSwap/releases/tag/v1.3.0)

1. 下载 `TskSkinSwap-PC-v1.3.0.zip` 并完整解压。
2. 如果游戏目录下没有 `mods` 文件夹，请自行新建一个。
3. 将解压出的 `TskSkinSwap` 文件夹放到 `<游戏目录>\mods\TskSkinSwap\`。
4. 完全关闭游戏，进入该 `TskSkinSwap` 文件夹，双击里面的 `Apply-TskSkinSwap.bat`。
5. 显示 `Completed successfully` 后启动游戏。

发布包已包含编译好的插件，不需要安装 .NET SDK。首次安装约需下载 1 GB 动画资源。详细说明见 [PC 版使用说明](README.pc.md)。

已经安装 PC 旧版的用户无需卸载：下载并完整解压 1.3.0，用新的 `TskSkinSwap` 文件夹覆盖原文件夹，然后在游戏关闭时再次运行 `Apply-TskSkinSwap.bat` 即可。已经下载且仍然有效的资源会继续复用。

### Android 手机独立版 0.5.0（推荐）

[下载 Android 手机独立版 0.5.0](https://github.com/YayiMiko/TSKSkinSwap/releases/tag/android-v0.5.0)

无需电脑、数据线、USB 调试或 Root。先通过 DMM GAMES STORE 安装并启动一次官方版，然后安装 Release 中的 `TskSkinSwap-Android-Phone-v0.5.0.apk`：

1. 打开“闪耀星骑士 MOD 更新器”，等待它找到手机中的游戏。
2. 点击“制作并安装 MOD”，按照手机提示完成卸载和安装。
3. 打开游戏并完成游戏资源下载。

首次从官方版切换到 MOD 版时，因为两者签名不同，游戏资源需要重新下载。安装成功后请保留更新器；以后本 MOD 发布新版时，覆盖安装新版更新器，再点击“更新 MOD”即可。详细说明见 [Android 版说明](README.android.md)。

### Android 电脑辅助版 0.4.0（旧版）

[下载 Android 电脑辅助版 0.4.0](https://github.com/YayiMiko/TSKSkinSwap/releases/tag/v1.3.0)

需要 Windows 电脑、数据线和 USB 调试，可继续作为旧设备的备用方案。

## 游戏更新后

PC 版先正常启动游戏完成更新，然后关闭游戏并运行 `Apply-TskSkinSwap.bat`。

Android 手机独立版遇到官方游戏更新时，先不要卸载 MOD 或更新器。打开 MOD 更新器检查；如果尚未找到新版官方安装包，请保留当前游戏并等待本项目更新说明。Android 电脑辅助版仍按旧流程连接手机后重新运行 `Apply-TskSkinSwap-Android.bat`。

## 常见问题

### 安装成功但动画没有变化

确认测试角色拥有成人变身动画，并实际触发“通常攻击 2”。首次安装或游戏更新后如暂未替换，请先到图鉴播放一次该角色的相关通常攻击动画，等加载完成后再试。游戏更新后请重新应用 MOD。

Android 首次请求某个角色的资源时，如果加载尚未完成，本次通常攻击 2 会保留原演出。先到图鉴播放一次该角色的相关通常攻击动画，等待加载完成后再试即可。

### 下载中断

PC 或 Android 电脑辅助版重新运行安装 BAT；已经完成的文件会被复用。Android 手机独立版重新打开更新器并再次操作即可。

### 如何恢复原版

PC 版：完全关闭游戏后运行 `Uninstall-TskSkinSwap.bat`。选择 `Complete uninstall` 会删除 MOD、下载资源和本地工具；选择 `Disable only` 则保留资源，方便之后快速恢复。

Android 手机独立版：卸载 MOD 版游戏，再通过 DMM GAMES STORE 安装官方版。Android 电脑辅助版仍可连接并授权手机后运行 `Uninstall-TskSkinSwap-Android.bat`。

## 资源说明

本仓库和 Release 不包含游戏动画或游戏安装包。请勿重新分发安装工具下载得到的游戏资源。

[English](README.en.md)
