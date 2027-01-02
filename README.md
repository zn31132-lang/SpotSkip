# 轻跳 · SpotSkip

一款面向 Android 的 Spotify 本机播放助手，使用 Java 编写。识别到音频广告时，轻跳会重启 Spotify 并尝试恢复播放。应用保留官方客户端，支持开机后自动恢复辅助服务。

[下载 APK](https://github.com/zn31132-lang/SpotSkip/releases/latest/download/SpotSkip-arm64.apk) · [发行说明与校验值](https://github.com/zn31132-lang/SpotSkip/releases/latest) · [首次设置](#首次设置) · [构建](#构建) · [权限与退出](SECURITY.md) · [English](README.en.md)

> [!WARNING]
> [Spotify 用户指南](https://www.spotify.com/legal/user-guidelines/)禁止绕过或拦截广告，以及制作或分发这类工具。违反指南可能导致账号被暂停或终止。轻跳是独立项目，与 Spotify 没有关联。

## 直接安装

1. 在 Android 12 及以上 ARM64 手机的主用户下打开 [APK](https://github.com/zn31132-lang/SpotSkip/releases/latest/download/SpotSkip-arm64.apk)。不同签名的旧版本无法覆盖安装。卸载会清除设置和配对。
2. 阅读[权限说明](SECURITY.md)，连接可信 Wi-Fi，在系统中启用开发者选项。通常需要在「关于手机」里连续点按版本号七次，具体路径因机型而异。
3. 打开轻跳，点「允许发送配对通知」，再点「开启通知读取权限」，在系统列表中选择轻跳。若系统限制了通知读取，请先查看 [Android 受限设置说明](https://support.google.com/android/answer/12623953?hl=zh-Hans)，确认信任所装应用后再决定是否继续。

## 首次设置

**从 1.2 起，支持本机无线调试的设备可在手机上完成设置，无需连接电脑。** 必须亲自确认系统授权和配对。不同厂商的后台限制和调试政策可能影响结果。

1. 点「首次配对 · 无需电脑」并确认。打开 USB 调试和无线调试两个开关。USB 调试只需开启开关，无需插线。
2. 在「无线调试」中点「使用配对码配对设备」。保留弹窗，下拉通知栏，展开「轻跳 · 配对本机」，点「输入配对码」，回复六位数字。不要在聊天或问题报告中分享配对码。
3. 返回轻跳，确认跳过服务在线。首次配对后默认采用手动恢复。若要自动恢复，保持无线调试开启，点「开启自动恢复」，阅读权限说明，再选择「允许并开启」。轻跳通过已配对的本机连接向系统申请修改安全设置的权限，获准后才显示已开启。
4. 关闭自己手动开启的无线调试，保留 USB 调试。自动恢复模式下，重启后解锁并连上可信 Wi-Fi 即可。手动模式下，再次启动辅助服务时请手动打开无线调试并点「用已有配对重连」。
5. 若通知读取也已连接，应显示「自动跳过已就绪」。播放本机 Spotify 时可以点「测试跳过」，此操作会重启播放器。请按需要允许轻跳在后台运行和自启动。

### 流量备用（1.3，可选）

打开自动恢复，连接可信 Wi-Fi，点「开启流量备用」并阅读确认提示。出门前检查「流量备用已就绪」。该功能默认关闭，会多启动一个具有 Android shell 权限的本机辅助进程，占用额外内存。

主进程退出时，在线的备用进程会直接接手。通知监听也会在本机尝试重连。两项操作都无需 Wi-Fi。两个进程都退出或手机重启后，请解锁并连接可信 Wi-Fi。轻跳会尝试用已有配对补齐缺少的进程。手机系统可能同时终止两个进程。

点「关闭流量备用」可结束备用进程。点「关闭辅助服务」会停止两个进程。仅暂停自动跳过会保留进程。

**持续离线时**，检查 USB 调试和可信 Wi-Fi。短时间内反复断开或恢复超时时会逐步延长重试间隔。系统省电策略也可能推迟重试。想立即重试可点「用已有配对重连」。只有系统忘记轻跳或本机配对密钥丢失时才需要重新输入配对码。

1.1 和 1.2 公开版用户可直接覆盖升级。建议在可信 Wi-Fi 下更新，以便新版重新连接辅助服务。原有配对会保留，流量备用需手动开启。若系统不支持无线调试或拒绝调试权限，纯手机方案可能不可用。

## 工作方式

1. 通知监听服务获得媒体会话访问权。轻跳只处理 `com.spotify.music` 的本机播放，忽略投放到其他设备的会话。
2. 优先检查广告标记和媒体 ID，缺少标记时再匹配多种语言的广告标签。正常歌曲、播客和本地音频的 ID 会排除标签匹配。
3. 辅助服务通过 Android 调试权限重启 Spotify。轻跳尝试在后台续播，必要时打开播放器。两次处理至少间隔 45 秒，手动测试也占用这段间隔。
4. 开启自动恢复后，手机首次解锁、服务中断或应用更新时会检查连接。需要恢复时，轻跳会尝试临时开启无线调试，通过本机回环地址连接，启动辅助服务后恢复无线调试的原状态。

**兼容范围** · Android 12 及以上、ARM64、系统主用户。在 Android 16 / ColorOS 16 的开发设备上，1.3 个人签名版已验证移动数据下的主备切换和连回 Wi-Fi 后的服务恢复。检测测试使用合成样例。真实广告、厂商后台限制和 Spotify 更新都可能影响结果，恢复时也可能切换曲目或改变队列。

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

## 可选的电脑方式

自行构建的用户可以用 Android Platform Tools 安装，并运行同次构建的 Windows 恢复工具。仅连接一台已授权的手机。USB 模式下每次重启都需再次运行恢复工具。

```powershell
$adb = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
& $adb -d install -r --user 0 .\out\SpotSkip.apk
.\out\Restore.exe
```

## 常见问题

| 现象 | 检查项 |
| --- | --- |
| 重启后辅助服务离线 | 解锁手机并连接可信 Wi-Fi，确认 USB 调试仍开启，再点「用已有配对重连」。系统清除配对后需重新配对。 |
| 识别服务未连接 | 在系统设置确认通知读取权限，再点「重新连接识别服务」。 |
| 只能普通切歌 | 辅助服务离线时只能尝试播放器允许的操作。请检查配对并点「用已有配对重连」。 |
| 测试后没有立即跳过 | 等待 45 秒冷却期，确认媒体实际从这台手机播放。 |

更多细节见 [权限、停止与卸载](SECURITY.md)。提交问题时请附 Android 版本、系统名称、Spotify 版本和复现步骤，隐去用户信息、设备标识及配对信息。

## 许可与致谢

项目源代码采用 [GNU GPL v3.0](LICENSE)（GPL-3.0-only）。第三方组件保留各自许可，详见 [依赖与致谢](NOTICE.md)。

感谢 [Hush](https://github.com/coldMEW/Hush/blob/main/docs/HOW-IT-WORKS.md) 对 Spotify 媒体标记和播放恢复过程的公开说明。运行轻跳无需安装 Hush 或 Shizuku。
