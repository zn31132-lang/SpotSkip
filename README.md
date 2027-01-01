# 轻跳 · SpotSkip

一款面向 Android 的 Spotify 本机播放助手，使用 Java 编写。识别到音频广告时，轻跳会重启 Spotify 并尝试恢复播放。应用保留官方客户端，支持开机后自动恢复辅助服务。

[下载 APK](https://github.com/zn31132-lang/SpotSkip/releases/latest/download/SpotSkip-arm64.apk) · [发行说明与校验值](https://github.com/zn31132-lang/SpotSkip/releases/latest) · [首次设置](#首次设置) · [构建](#构建) · [权限与退出](SECURITY.md) · [English](README.en.md)

> [!WARNING]
> [Spotify 用户指南](https://www.spotify.com/legal/user-guidelines/)禁止绕过或拦截广告，以及制作或分发这类工具。违反指南可能导致账号被暂停或终止。轻跳是独立项目，与 Spotify 没有关联。

## 直接安装

1. 在 Android 12 或更高版本的 ARM64 手机上，用主用户下载上方的 **SpotSkip-arm64.apk** 并打开安装。界面为中文。若系统提示签名冲突，请先确认已安装版本的来源。卸载旧版会清除设置和配对。
2. 打开轻跳，允许通知和通知读取。阅读[权限说明](SECURITY.md)。完整的跳过功能首次设置需要一台有 Android Platform Tools 的电脑和 USB 数据线。
3. 在手机上开启 USB 调试，连接可信电脑并确认授权。只连接这台安卓手机，在电脑的 Platform Tools 目录打开 PowerShell，运行下方命令。

```powershell
.\adb.exe -d shell pm grant --user 0 local.spotskip android.permission.WRITE_SECURE_SETTINGS
```

4. 连接可信 Wi-Fi，在轻跳点「首次配对并开启」，进入「无线调试 → 使用配对码配对设备」。保留弹窗，在轻跳通知中输入配对码。显示「自动跳过已就绪」后即可拔线。重启后解锁并连上可信 Wi-Fi，保留 USB 调试开启。

以上步骤适用于直接下载的 APK。无需编译或运行 Windows 恢复工具。下方另有自行构建和 USB 模式说明。

## 工作方式

1. 通知监听服务获得媒体会话访问权。轻跳只处理 `com.spotify.music` 的本机播放，忽略投放到其他设备的会话。
2. 优先检查广告标记和媒体 ID，缺少标记时再匹配多种语言的广告标签。正常歌曲、播客和本地音频的 ID 会排除标签匹配。
3. 辅助服务通过 Android 调试权限重启 Spotify。轻跳尝试在后台续播，必要时打开播放器。两次处理至少间隔 45 秒，手动测试也占用这段间隔。
4. 开启自动恢复后，手机首次解锁、服务中断或应用更新时会检查连接。需要恢复时，轻跳会尝试临时开启无线调试，通过本机回环地址连接，启动辅助服务后恢复无线调试的原状态。

**兼容范围** · Android 12 及以上、ARM64、系统主用户。开发版在 Android 16 / ColorOS 16 上验证过模拟中断续播、辅助服务重连和整机重启恢复。检测测试使用合成样例。真实广告、厂商后台限制和 Spotify 更新都可能影响结果，恢复时也可能切换曲目或改变队列。

## 构建

准备 Windows x64、PowerShell 7.2+、JDK 17 和 Android SDK。在 SDK Manager 中安装 Platform 35、Build Tools 35.0.0 和 Platform Tools。设置 `ANDROID_HOME`，确保 `java`、`javac`、`jar` 和 `keytool` 在 PATH 中。Windows 恢复工具使用系统的 .NET Framework 4.x 编译器。

在仓库根目录运行以下命令。

```powershell
pwsh -File .\build.ps1
```

脚本先运行测试，再按 [依赖清单](dependencies.json) 下载依赖并检查 SHA-256。输出目录包含以下文件。

| 文件 | 用途 |
| --- | --- |
| `out\SpotSkip.apk` | 由当前 Windows 用户的本地密钥签名的安卓应用 |
| `out\Restore.exe` | 可选的 USB 恢复工具，只接受同一次构建的 APK |

签名密钥保存在 `%USERPROFILE%\.android\spotskip-community`，密码通过 Windows DPAPI 保护。请保留自己的密钥，不要提交到仓库。不同签名无法直接覆盖安装。自行构建的 Restore.exe 只能与同次构建的 APK 配合使用。

只运行检测测试时，有 JDK 即可。

```sh
javac -encoding UTF-8 -d out/tests src/Detect.java tests/DetectTest.java
java -cp out/tests local.spotskip.DetectTest
```

## 首次设置

先阅读[权限与安全说明](SECURITY.md)。只在自己控制的手机、电脑和可信 Wi-Fi 上操作。确保只接入一台已授权 USB 调试的 Android 设备。

```powershell
$adb = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
& $adb -d install -r --user 0 .\out\SpotSkip.apk
```

1. 打开轻跳，允许通知以及通知读取。根据手机系统开启应用自启动、允许后台运行。
2. **选择恢复方式**。只用 USB 时，运行本次构建的 `out\Restore.exe`。如需自动恢复，另行授予下文的设置权限，再点「首次配对并开启」。
3. 在开发者选项中打开「无线调试 → 使用配对码配对设备」。保留弹窗，在轻跳通知中输入六位数。配对码不要发给他人。
4. 确认显示「自动跳过已就绪」。在手机上播放 Spotify 时，点「测试跳过」可以模拟中断。测试会重启播放器。

只有选择自动恢复时才需要下面这条命令。该权限可修改系统级设置。

```powershell
& $adb -d shell pm grant --user 0 local.spotskip android.permission.WRITE_SECURE_SETTINGS
```

## 常见问题

| 现象 | 检查项 |
| --- | --- |
| 重启后辅助服务离线 | 解锁手机并连接可信 Wi-Fi，确认 USB 调试仍开启，再点「立即恢复」。系统清除配对后需重新配对。 |
| 识别服务未连接 | 在系统设置确认通知读取权限，再点「重新连接识别服务」。 |
| 只能普通切歌 | 辅助服务离线时只能尝试播放器允许的操作。可使用同次构建的 USB 恢复工具。 |
| 测试后没有立即跳过 | 等待 45 秒冷却期，确认媒体实际从这台手机播放。 |

更多细节见 [权限、停止与卸载](SECURITY.md)。提交问题时请附 Android 版本、系统名称、Spotify 版本和复现步骤，隐去用户信息、设备标识及配对信息。

## 许可与致谢

项目源代码采用 [GNU GPL v3.0](LICENSE)（GPL-3.0-only）。第三方组件保留各自许可，详见 [依赖与致谢](NOTICE.md)。

感谢 [Hush](https://github.com/coldMEW/Hush/blob/main/docs/HOW-IT-WORKS.md) 对 Spotify 媒体标记和播放恢复过程的公开说明。运行轻跳无需安装 Hush 或 Shizuku。
