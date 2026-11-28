# Terracotta（陶瓦）第三方组件

- 上游：https://github.com/burningtnt/Terracotta
- 版本：v0.4.2
- 许可：AGPL-3.0-or-later，附上游 README 中的例外条款

## 本仓库包含的内容

| 路径 | 说明 |
| --- | --- |
| `libs/jniLibs/arm64-v8a/libterracotta.so` | 上游未修改的 Android 原生库 |
| `libs/jniLibs/x86_64/libterracotta.so` | 上游未修改的 Android 原生库 |
| `app/src/main/java/net/burningtnt/terracotta/TerracottaAndroidAPI.java` | 上游官方 JNI API 类（随 App 编译） |
| `TerracottaAndroidAPI.java` | 同一 API 类的参考副本 |
| `LICENSE` | 上游 AGPL-3.0 文本 |

原生库与 API 类均来自上游 v0.4.2，未做修改。

## 上游许可例外（摘自上游 README）

> **AGPL 的例外情况:**
>
> 作为特例，如果您的程序通过以下方式利用本作品，则相应的行为不会导致您的作品被 AGPL 协议涵盖。
> 1. 您的程序通过打包的方式包含本作品未经修改的二进制形式，而没有静态或动态地链接到本作品；或
> 2. 您的程序通过本作品提供的进程间通信接口（如 HTTP API）与未经修改的本作品应用程序进行交互，且在您的程序用户界面明显处标识了本作品的版权信息。

本项目通过 JNI 直接加载并调用 `libterracotta.so`，属于动态链接，因此**不依赖**上述例外，
整体仍按 AGPL-3.0-or-later 发布。若你希望以其它许可证分发，请先获得上游版权所有者的许可。
