# 陶瓦联机（TaowaLink）Android 客户端

一个真正能用的《我的世界》Java 版局域网联机工具，基于
[Terracotta（陶瓦）](https://github.com/burningtnt/Terracotta) v0.4.2 官方 Android JNI 内核，
不是只有界面的演示 App。

- 包名：`com.taowalink.app`
- 版本：1.0.1（versionCode 2）
- minSdk 26（Android 8.0），targetSdk / compileSdk 37（Android 17）
- 架构：`arm64-v8a`、`x86_64`（16 KB page size 已对齐）
- 安装包：GitHub Release 中的 `TaowaLink-1.0.1-android17.apk`（约 16.3 MB；仓库不提交 APK）

## ⬇️ 下载安装

**不熟悉 GitHub 也没关系，直接点下面这个链接下载 APK：**

### [👉 点击下载 TaowaLink 1.0.1（Android 17，16.3 MB）](https://github.com/ACEqww/TaowaLink/releases/latest/download/TaowaLink-1.0.1-android17.apk)

下载后传到手机上安装即可（需要允许“安装未知来源应用”）。

如果上面的按钮打不开，可以：

1. 打开 [Releases 页面](https://github.com/ACEqww/TaowaLink/releases/latest)；
2. 在 **Assets** 里点 `TaowaLink-1.0.1-android17.apk` 下载。

> 固定版本直链（不随最新版变化）：
> <https://github.com/ACEqww/TaowaLink/releases/download/v1.0.1/TaowaLink-1.0.1-android17.apk>

更完整的介绍页（截图、FAQ、SHA-256 校验、English 简介）：
<https://aceqww.github.io/TaowaLink/>

## 界面

| 主界面 | VPN 分流提示 |
| --- | --- |
| ![主界面](screenshot-home.png) | ![VPN 分流](screenshot-vpn-scope.png) |

## 功能

- **加入大厅**：输入 `U/XXXX-XXXX-XXXX-XXXX` 房间码，自动校验并建立 VPN 通道。
- **创建大厅**：自动扫描 Minecraft 局域网世界；扫描到后生成房间码，一键复制发给朋友。
  也可以手动输入一个已有房间码，或刷新状态。
- **连接日志**：固定在界面下方，实时显示 App 状态与 Terracotta 原生日志，可复制、清空、收起。
- **状态面板**：待机、扫描中、建立通道、已连接、异常等状态都有中文说明和对应操作按钮。
- **自检**：查看版本、Android/ABI、内核、VPN、本地网络、通知权限、当前状态。
- **玩家名**：设置显示给大厅成员的名字（陶瓦不需要 Natayark 账号，因此没有登录）。
- **联机应用（VPN 分流）**：「玩家 → 联机应用」默认只把 Minecraft 启动器放进 VPN，
  手机上的其他应用走原来的网络，不会因为开 VPN 而断网；也可以手动选择其它应用，
  或切回「全部应用」的旧行为。
- **深色 UI**：`#0F1012` 深黑灰背景，正文 15–16sp、标题 17–20sp、按钮 15–16sp，符合“字不能太小”。

## 使用

房主：

1. 打开 Minecraft Java 版，进入世界。
2. 按 ESC →「对局域网开放」。
3. 回到陶瓦联机，点「创建」，首次会请求 VPN 与本地网络权限。
4. 扫描到世界后复制大厅编号发给朋友，保持 App 在后台运行。

加入者：

1. 输入朋友发来的大厅编号，点「加入」。
2. 等待状态变为「已连接」，界面会显示 `127.0.0.1` 地址。
3. 打开游戏 → 多人游戏 → 局域网大厅加入。

## 构建

项目不使用 Gradle，直接调用 Android SDK 工具链（`build.ps1`）：

```
aapt2 compile/link → javac (Java 8) → d8 → 打包 APK（.so 不压缩）
→ zipalign -P 16 → apksigner（debug keystore）
```

要求：

- JDK 21（设置 `JAVA_HOME`）
- Android SDK：platform `android-37.2`、build-tools `37.0.0`
- Python 3（`scripts/package_apk.py`）

```powershell
# 默认路径：D:\AndroidSdk 与 C:\Program Files\Java\jdk-21.0.11
powershell -File build.ps1

# 自定义路径 / 版本号
$env:ANDROID_SDK_ROOT = 'C:\Android\Sdk'
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
powershell -File build.ps1 -VersionCode 3 -VersionName 1.0.2
```

产物：`D:\DSH\TaowaLink\build\TaowaLink.apk`。首次构建会自动生成
`build\debug.keystore`（仅用于本地调试，已被 `.gitignore` 忽略）。

## 目录结构

```
app/src/main/            Java 源码、资源、Manifest
  java/com/taowalink/app 应用代码
  java/net/burningtnt/terracotta  Terracotta 官方 JNI API
libs/jniLibs/            上游未修改的 libterracotta.so（arm64-v8a / x86_64）
docs/                    上游 API 参考、许可证
third_party/terracotta/  上游许可证与 API 副本
scripts/                 图标生成、APK 打包脚本
build.ps1                无 Gradle 构建脚本
```

## 开源许可

本项目以 **AGPL-3.0-or-later** 发布，与上游 Terracotta 保持一致；完整文本见
[`LICENSE`](LICENSE)，第三方声明见 [`NOTICE.md`](NOTICE.md)。

如果你修改后分发（包括把 App 放到应用商店或提供网络服务），需要按 AGPL
公开对应源代码，并保留 Terracotta 的版权与许可声明。

## 发布 Release

仓库本身不提交 APK 与签名文件（见 `.gitignore`）。发布时在 GitHub 上创建
Release，上传 `TaowaLink-<version>-android17.apk`，并附上 SHA-256。
debug 签名只适合测试；正式分发请改用你自己的 release keystore，并妥善保管。

## 测试情况（重要）

- UI、VPN 授权、创建扫描、加入校验、异常与重置、各对话框均已在 **Android 16（API 36）模拟器**
  上实际跑通；APK 本身 targetSdk/compileSdk 为 37。
- Google 官方的 **Android 17（API 37）模拟器**在这台机器上存在 SurfaceFlinger 崩溃
  （`!rcEnc->featureInfo()->hasReadColorBufferDma`，RegionSampling 线程），系统服务反复重启，
  无法稳定安装/截图，因此未能在 API 37 模拟器上完成同等验证；这是模拟器缺陷，不是 App 崩溃。
- Android 17 对 targetSdk ≥ 37 的应用强制「本地网络保护」：已声明
  `android.permission.ACCESS_LOCAL_NETWORK`，并在创建/加入前按 API 37 运行时申请；
  API 36 及以下自动跳过。
- 已在 API 36 上确认 APK 可安装、启动、申请 VPN、扫描局域网、加入失败后正确进入异常态并可重置。
- 1.0.1 修复「开启 VPN 后手机其他应用断网」：VPN 现在默认只接管 Minecraft 启动器，
  其他应用被排除在 VPN 之外（与 Terracotta 官方 Android API 允许的 `addAllowedApplication` 用法一致）。
  当没有检测到 Minecraft 启动器时，加入/创建前会弹出提示，建议先选择联机应用，避免误接管全部应用。
  已在 API 36 模拟器上用 Chrome 作为被接管应用验证：`dumpsys connectivity` 中 VPN 只包含该应用 UID，
  VPN 开启期间系统 shell / 其他应用仍可正常建立 TCP 连接。

## 权限

`INTERNET`、`ACCESS_NETWORK_STATE`、`ACCESS_WIFI_STATE`、`CHANGE_WIFI_MULTICAST_STATE`、
`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`POST_NOTIFICATIONS`、`WAKE_LOCK`、
`ACCESS_LOCAL_NETWORK`（Android 17）。

## 开源与许可

本应用通过 Terracotta 官方 Android JNI API 集成其**未修改的二进制**，Terracotta 以
AGPL-3.0-or-later 发布，© 2023–2026 burningtnt and contributors。App 内置「开源许可」页面，
展示完整 AGPL-3.0 文本与版权声明；主界面底部也保留了
“Powered by Terracotta v0.4.2 · AGPL-3.0 · © burningtnt” 字样。

## 已知限制

- 使用 debug 签名，正式发布请换成自己的 release keystore。
- 仅提供 arm64-v8a 与 x86_64；armeabi-v7a / x86 设备无法安装（官方预编译包未提供稳定 v7a 下载）。
- 只支持陶瓦 v0.4.2 的 `U/` 房间码（scaffolding），旧版 TerracottaLegacy / PCL2CE 码已不支持。
- 需要双方都安装 Minecraft Java 版并允许 VPN；房主必须在游戏里「对局域网开放」。

## English

**TaowaLink** is an unofficial Android client for
[Terracotta](https://github.com/burningtnt/Terracotta) — a room-code based LAN
multiplayer tool for **Minecraft Java Edition**. It uses Terracotta's official
Android JNI API and the unmodified `libterracotta.so`, and is released under
**AGPL-3.0-or-later**.

- **Download APK (16.3 MB):**
  <https://github.com/ACEqww/TaowaLink/releases/latest/download/TaowaLink-1.0.1-android17.apk>
- **Release page:** <https://github.com/ACEqww/TaowaLink/releases/latest>
- **Landing page (screenshots, FAQ):** <https://aceqww.github.io/TaowaLink/>

Features:

- Join a host with a `U/XXXX-XXXX-XXXX-XXXX` room code.
- Host a world by scanning Minecraft's LAN world, then share the generated code.
- VPN split tunneling: only the Minecraft launcher is routed through the VPN,
  so other apps keep their internet connection.
- Live connection log, Chinese UI, Android 8.0+ (targetSdk 37 / Android 17).
- Native ABIs: `arm64-v8a`, `x86_64`.

Keywords: Minecraft Java Edition Android LAN, Terracotta Android client,
TaowaLink APK, room code multiplayer, Minecraft mobile multiplayer.

Terracotta © 2023–2026 burningtnt and contributors, licensed under AGPL-3.0.
This project is not affiliated with Mojang Studios or Microsoft.
