# 贡献指南

感谢你愿意参与陶瓦联机！

## 提交 Issue

请尽量包含：

- 手机型号、Android 版本、App 版本
- Minecraft 启动器（FCL / PojavLauncher / Zalith / 其他）及版本
- 复现步骤、预期结果、实际结果
- 连接日志（App 底部「连接日志」→ 复制）或 `adb logcat` 相关片段

## 提交 Pull Request

1. Fork 仓库并从 `main` 创建分支。
2. 保持现有代码风格：纯 Java、无 AndroidX、程序化 UI、无 Gradle。
3. 修改后至少执行一次 `powershell -File build.ps1`，确认能产出 APK。
4. 在 PR 中说明改动目的、测试设备与验证步骤；涉及 VPN/分流逻辑时请附
   `dumpsys connectivity` 的 VPN UIDs 片段。
5. 提交信息使用简明的中文或英文均可。

## 许可证

向本仓库提交代码即表示你同意以 AGPL-3.0-or-later 发布你的贡献，并确认你有权这样做。
请勿提交从别处复制来的、许可证不兼容的代码。
