# 闪耀星骑士 PC 动画替换 MOD

这是 PC 正式版 Release 1.3.0。安装后，支持角色发动“通常攻击 2”时出现的演出会替换为该角色的高画质成人变身动画（R18）。“通常攻击 1”保留游戏原始演出，实际攻击动作、伤害和战斗速度不会改变。

> 想要顺带移除马赛克的话，请看 [PC 去码验证版 0.1](https://github.com/YayiMiko/TSKSkinSwap/releases/tag/pc-uncensor-v0.1.0)（独立版本，见下）。

## 当前不支持的角色

露露（`[炎宿せし宝石] ルルゥ`）当前不会应用 MOD，通常攻击时继续使用游戏原始演出。

## 使用条件

- Windows PC 版《闪耀星骑士》。
- 首次安装需下载约 1 GB 动画资源，并预留约 2 GB 磁盘空间。
- 安装或更新 MOD 前必须完全关闭游戏。

## 安装

1. 完整解压 `TskSkinSwap-PC-v1.3.0.zip`。
2. 打开游戏目录。如果其中没有 `mods` 文件夹，请自行新建一个。
3. 把解压出的 `TskSkinSwap` 文件夹放入：

   ```text
   <游戏目录>\mods\TskSkinSwap\
   ```

4. 进入 `<游戏目录>\mods\TskSkinSwap\`，双击里面的 `Apply-TskSkinSwap.bat`。
5. 等待窗口显示 `Completed successfully`，然后启动游戏。

发布包已经包含编译好的插件，不需要安装 .NET SDK。首次运行会自动准备运行组件和动画资源；以后正常启动游戏即可，无需每次运行安装工具。

## 从旧版升级

无需先卸载旧版。

1. 完全关闭游戏。
2. 下载并完整解压 `TskSkinSwap-PC-v1.3.0.zip`。
3. 用新的 `TskSkinSwap` 文件夹覆盖原来的 `<游戏目录>\mods\TskSkinSwap\`。
4. 双击新版文件夹里的 `Apply-TskSkinSwap.bat`。
5. 显示 `Completed successfully` 后启动游戏。

安装工具会复用已经下载且仍然有效的资源，不会无条件重新下载全部内容。下载中断后会从未完成的 Bundle 继续。

## 游戏更新后

先正常启动游戏一次并完成更新，然后关闭游戏，再次双击 `Apply-TskSkinSwap.bat`。工具会先完整准备并验证新版文件，再替换现有安装。若中途失败，旧文件不会被破坏，但 MOD 会保持停用，成功重装后才会恢复。

## PC 去码验证版 0.1

如果你还想移除画面中的马赛克局部，可以改用 [PC 去码验证版 0.1](https://github.com/YayiMiko/TSKSkinSwap/releases/tag/pc-uncensor-v0.1.0)（`TskSkinSwap-PC-Uncensor-v0.1.0.zip`）。安装方法与本页相同。

注意：游戏资源通常没有藏在马赛克下面的完整无码原画。去掉马赛克后，多数角色只会显示平滑肤色、简单阴影或留白，通常看不到更多身体细节——这不是安装失败。少数角色可能仍有马赛克，或出现身体局部、头发、衣物和特效缺失。想回到通常版时，用 PC 正式版 1.3.0 覆盖 `mods\TskSkinSwap` 并重新运行 `Apply-TskSkinSwap.bat` 即可。

## 卸载

双击 `Uninstall-TskSkinSwap.bat`，然后选择：

1. `Complete uninstall`：删除 MOD、下载资源和本地工具，并自动删除 `mods\TskSkinSwap` 文件夹。若 BepInEx 由本 MOD 安装且没有其他插件正在使用，也会一并移除。
2. `Disable only`：只停用 MOD，保留下载资源和工具，之后运行 `Apply-TskSkinSwap.bat` 即可快速恢复。

卸载前必须完全关闭游戏。检测到其他 BepInEx 插件时，彻底卸载会保留共用的 BepInEx 环境，不会影响其他 MOD。

## 常见问题

### 提示游戏正在运行

关闭游戏后重试。必要时在任务管理器中确认 `twinkle_starknightsX.exe` 已退出。

### 下载失败

确认电脑可以访问 GitHub 和游戏官方资源服务器，然后重新运行 BAT。已完成的文件不会重复下载。

### 动画没有变化

确认角色拥有成人变身动画，并实际触发“通常攻击 2”。首次安装或游戏更新后如暂未替换，请先到图鉴播放一次该角色的相关通常攻击动画，等加载完成后再试。游戏更新后请重新应用 MOD。

## 资源说明

下载包不包含游戏动画。安装工具会根据当前客户端获取资源并仅保存在本机，请勿重新分发这些资源。

## License

本项目采用 [MIT + NO CLAUDE License (MITNC-1.0)](LICENSE)，© 2026 YayiMiko。这是源码可见许可，不是 OSI 开源许可：除 LICENSE 第 2 条定义的排除方（Anthropic, PBC 及其关联方等）外，其他使用者仍可按 MIT 式条款使用、修改、分发和销售本项目；再分发时须保留本许可及排除条款。

第三方依赖和上游组件适用各自的许可证，见 [THIRD_PARTY.md](THIRD_PARTY.md)。本许可不改变游戏动画、游戏安装包、下载所得资源及其他第三方内容的权利归属。
