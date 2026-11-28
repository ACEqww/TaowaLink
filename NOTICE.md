# 版权与第三方声明

## TaowaLink

Copyright (C) 2026 TaowaLink contributors

本项目以 **GNU Affero General Public License v3.0 or later（AGPL-3.0-or-later）**
发布，完整许可文本见根目录 [`LICENSE`](LICENSE)。

这意味着：你可以自由使用、修改和分发本项目的代码，但如果分发修改后的版本，
必须以同样的许可证公开对应源代码；如果把它作为网络服务提供，也需要向用户提供源码。

## Terracotta（陶瓦）

本项目的联机能力来自 [Terracotta](https://github.com/burningtnt/Terracotta)
官方 Android JNI 内核，版本 **v0.4.2**。

- 版权：© 2023–2026 burningtnt and contributors
- 许可：AGPL-3.0-or-later
- 源码：https://github.com/burningtnt/Terracotta
- 上游许可文本：[`third_party/terracotta/LICENSE`](third_party/terracotta/LICENSE)
- 组件说明与许可例外：[`third_party/terracotta/README.md`](third_party/terracotta/README.md)

App 中通过官方 `net.burningtnt.terracotta.TerracottaAndroidAPI` 调用其**未修改的**
`libterracotta.so` 二进制；原生库位于 `libs/jniLibs/arm64-v8a/` 与
`libs/jniLibs/x86_64/`，版权归上游作者所有。

`docs/TerracottaAndroidAPI.java` 与 `third_party/terracotta/TerracottaAndroidAPI.java`
是上游 API 类的参考副本；工程中实际编译的是
`app/src/main/java/net/burningtnt/terracotta/TerracottaAndroidAPI.java`。

## 其他

Minecraft 是 Mojang Studios / Microsoft 的商标。本项目与 Mojang、Microsoft、
Terracotta 作者均无隶属或背书关系。
