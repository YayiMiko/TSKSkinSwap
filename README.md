# 闪耀星骑士 通常攻击演出替换 MOD

本 MOD 会把《闪耀星骑士》中角色发动“通常攻击 2”时出现的演出，替换成该角色的高画质成人变身动画（R18）。“通常攻击 1”保持游戏原始演出，实际攻击动作、伤害和战斗速度不会改变。

PC 正式版 1.3.0 和 Android 手机独立版 0.6.0 都只替换“通常攻击 2”。

首次安装或游戏更新后，如果某个角色的动画暂未替换，先到图鉴里播放一次该角色的相关通常攻击动画，等加载完成后再试即可。

当前不支持露露（`[炎宿せし宝石] ルルゥ`）。PC 和 Android 版都会跳过她，通常攻击时继续使用游戏原始演出。

游戏动画资源不会包含在下载包里。安装工具会根据你的游戏版本获取所需资源，并尽量复用已经下载的内容。

## 选择版本

本 MOD 有三个版本，分别对应不同的使用场景，请按需选择。

### PC 正式版 1.3.0（推荐）

适用于 Windows PC 版游戏，一键安装、更新和卸载。

[下载 PC 正式版 1.3.0](https://github.com/YayiMiko/TSKSkinSwap/releases/tag/v1.3.0)

1. 完整解压 `TskSkinSwap-PC-v1.3.0.zip`。
2. 如果游戏目录下没有 `mods` 文件夹，请自行新建一个。
3. 把解压出的 `TskSkinSwap` 文件夹放到 `<游戏目录>\mods\TskSkinSwap\`。
4. 完全关闭游戏，双击 `TskSkinSwap` 文件夹里的 `Apply-TskSkinSwap.bat`。
5. 显示 `Completed successfully` 后启动游戏。

发布包已包含编译好的插件，不需要安装 .NET SDK。首次安装需下载约 1 GB 动画资源。从旧版升级无需卸载：用新解压的 `TskSkinSwap` 文件夹覆盖原文件夹，再运行一次 `Apply-TskSkinSwap.bat` 即可，已下载且仍有效的资源会继续复用。详细说明见 [PC 正式版使用说明](README.pc.md)。

### PC 去码验证版 0.1

独立于 PC 正式版的实验版本。安装后仍会替换“通常攻击 2”，并移除其中能识别的马赛克局部。

[下载 PC 去码验证版 0.1](https://github.com/YayiMiko/TSKSkinSwap/releases/tag/pc-uncensor-v0.1.0)

安装方法同 PC 正式版：解压 `TskSkinSwap-PC-Uncensor-v0.1.0.zip`，用其中的 `TskSkinSwap` 文件夹覆盖 `<游戏目录>\mods\TskSkinSwap\`，再运行 `Apply-TskSkinSwap.bat`。

**重要**：游戏资源通常没有藏在马赛克下面的完整无码原画。去掉马赛克后，多数角色只会显示平滑肤色、简单阴影或留白，通常看不到更多身体细节——这不是安装失败。少数角色可能仍有马赛克，或出现身体局部、头发、衣物和特效缺失；遇到这种情况，请换回 PC 正式版 1.3.0。露露仍不应用本版本。

### Android 手机独立版 0.6.0

无需电脑、数据线、USB 调试或 Root。

[下载 Android 手机独立版 0.6.0](https://github.com/YayiMiko/TSKSkinSwap/releases/tag/android-v0.6.0)

1. 安装 Release 中的 `TskSkinSwap-Android-Phone-v0.6.0.apk`。
2. 打开“闪耀星骑士 MOD 更新器”。如果手机已装官方版，更新器会自动找到；如果没有，按画面提示打开 DMM GAMES STORE 安装。
3. 点击“制作并安装 MOD”，按手机提示完成卸载和安装。
4. 打开游戏，完成游戏资源下载。

首次从官方版切到 MOD 版时，两者签名不同，游戏资源需要重新下载。安装成功后请保留更新器——它保存着制作游戏 MOD 所需的签名密钥，0.6.0 起也会自动检查更新器的新版本。详细说明见 [Android 版使用说明](README.android.md)。

> 旧版「Android 电脑辅助版 0.4.0」因依赖的兼容安装包换了包名和签名，当前可能无法安装或更新，已停止支持，仅作为历史归档保留。Android 用户请使用上面的手机独立版 0.6.0。

## 游戏更新后

**PC 版**：先正常启动游戏完成更新，再关闭游戏，运行 `Apply-TskSkinSwap.bat`。

**Android 手机独立版**：不要直接在 DMM 中覆盖安装。打开 MOD 更新器，点击“游戏提示更新时点这里”，按画面提示依次安装官方新版并重新制作 MOD。默认需要重新下载游戏资源；[Android 版说明](README.android.md)也提供了可选的手动迁移方法。

## 常见问题

### 安装成功但动画没变化

确认测试角色拥有成人变身动画，并实际触发“通常攻击 2”。首次安装或游戏更新后如暂未替换，先到图鉴播放一次该角色的相关通常攻击动画，等加载完成后再试。游戏更新后请重新应用 MOD。

### 下载中断

PC 版重新运行安装 BAT，已经完成的文件会被复用。Android 手机独立版重新打开更新器，再操作一次即可。

### 如何恢复原版

**PC 版**：完全关闭游戏后运行 `Uninstall-TskSkinSwap.bat`。选 `Complete uninstall` 会删除 MOD、下载资源和本地工具；选 `Disable only` 只停用 MOD，保留资源，方便之后快速恢复。

**Android 手机独立版**：卸载 MOD 版游戏，再通过 DMM GAMES STORE 安装官方版。

## 资源说明

本仓库和 Release 不包含游戏动画、游戏安装包或生成的映射文件。请勿重新分发安装工具下载得到的游戏资源。

## License

本项目采用 [MIT + NO CLAUDE License (MITNC-1.0)](LICENSE)，© 2026 YayiMiko。这是源码可见许可，不是 OSI 开源许可：除 LICENSE 第 2 条定义的排除方（Anthropic, PBC 及其关联方等）外，其他使用者仍可按 MIT 式条款使用、修改、分发和销售本项目；再分发时须保留本许可及排除条款。

第三方依赖和上游组件适用各自的许可证，见 [THIRD_PARTY.md](THIRD_PARTY.md)。本许可不改变游戏动画、游戏安装包、下载所得资源及其他第三方内容的权利归属。
