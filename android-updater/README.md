# 闪耀星骑士 MOD 更新器

这是 Android 手机独立版的更新器源代码。普通用户请从仓库首页进入正式发布页，下载 `TskSkinSwap-Android-Phone-v0.6.0.apk`，无需自行构建。

更新器会识别手机中已安装的《闪耀星骑士》，制作只替换“通常攻击 2”的 MOD 版，并交由 Android 系统确认安装。缺失的变身资源由游戏自身按需下载。

首次从官方版切换时，因为应用签名不同，需要重新安装游戏并重新下载游戏资源。官方游戏更新后，更新器会引导用户安装官方新版并重新制作 MOD；请勿卸载更新器或清除其数据。

开发构建需要先生成 Android 运行时，再使用 JDK 17、Android SDK 35 和 Gradle 8.9：

```powershell
.\Build-Android-Updater.ps1
```
