# SpotSkip · 轻跳

[中文](README.md) · [Source license](LICENSE) · [Dependencies](NOTICE.md)

An experimental Android companion for Spotify. It watches local playback, detects ad metadata, then tries to restart the player and resume music. It does not modify the Spotify APK or require Hush or Shizuku.

> [!WARNING]
> The [Spotify User Guidelines](https://www.spotify.com/legal/user-guidelines/) prohibit bypassing or blocking ads, including creating or distributing tools designed to do so. Violations may result in account suspension or termination. This is an independent project with no affiliation to Spotify.

## Install the release APK

[Download SpotSkip for ARM64](https://github.com/zn31132-lang/SpotSkip/releases/latest/download/SpotSkip-arm64.apk) · [Release notes and checksum](https://github.com/zn31132-lang/SpotSkip/releases/latest)

Install the APK on an ARM64 phone running Android 12 or newer in the primary profile. The UI is in Chinese. Allow notifications and notification access. A different signing key prevents installing over an existing build. Removing a previous build clears its settings and pairing.

Starting with 1.2, supported phones can complete setup without a computer. Read the security notes first. Connect to trusted Wi-Fi and enable Developer options.

1. Allow notifications (**允许发送配对通知**) and notification access (**开启通知读取权限**). If the OS restricts access, review [Android's restricted settings guidance](https://support.google.com/android/answer/12623953).
2. Choose **首次配对 · 无需电脑**. Enable USB debugging and Wireless debugging. No cable is needed. Choose “Pair device with pairing code” and keep the dialog open. Enter the code in the SpotSkip notification on the same phone.
3. Return to SpotSkip. Manual recovery works without the system-settings grant. To opt into automatic recovery, tap **开启自动恢复**, review the permission explanation, and tap **允许并开启**. Only then will SpotSkip request WRITE_SECURE_SETTINGS through the paired local connection.
4. Turn off the wireless debugging switch you enabled manually. Keep USB debugging enabled. Wait for **自动跳过已就绪**. After reboot, unlock once and connect to trusted Wi-Fi. In manual mode, enable wireless debugging and tap **用已有配对重连** to reconnect. Automatic recovery reuses the saved pairing, waits for Wi-Fi and spaces out retries after repeated interruptions. Try the reconnect button before pairing again. Only enter a new code if the original pairing is no longer valid.

OEM or administrator restrictions may prevent pairing or the optional grant. The USB-only Restore.exe is for matching self-builds.

### On-device updates in 1.4

Users of older public builds should install the latest public APK over the current app once. Starting with 1.4, SpotSkip checks GitHub for the latest stable release about once a day, subject to Android scheduling. Tap **版本更新** to check manually or turn off daily checks. GitHub receives standard HTTPS request information, including your IP address.

Tap the notification or **发现新版**, review the release notes, and select **下载** to download. The app checks the SHA-256 digest, package name, version and signing certificate before offering **安装**. Android may ask you to allow installs from this source. Return to SpotSkip, tap install and confirm in the system installer. You can revoke the permission afterwards. Builds signed with a different key cannot install the public update directly.

### Optional mobile data standby in 1.3

After enabling automatic recovery, connect to trusted Wi-Fi, tap **开启流量备用** and review the confirmation. This feature is off by default. It starts one additional local helper with Android shell privileges and uses extra memory. Check for **流量备用已就绪** before leaving Wi-Fi.

If the primary helper exits, the standby can take over without Wi-Fi. Notification access also retries locally. The OS may terminate both helpers. After a reboot or loss of both helpers, unlock and reconnect to trusted Wi-Fi to restart them. Tap **关闭流量备用** to stop the standby or **关闭辅助服务** to stop both.

## Build from source

Use Windows x64, PowerShell 7.2+, JDK 17, the .NET Framework 4.x compiler, Android SDK Platform 35, Build Tools 35.0.0 and Platform Tools. Set `ANDROID_HOME` to the SDK directory. Add the JDK tools to PATH.

```powershell
pwsh -File .\build.ps1
```

The script tests detection, retry delays and local failover, downloads and verifies the pinned dependencies, and creates `out\SpotSkip.apk` and `out\Restore.exe`. Keys are local to the Windows user under `%USERPROFILE%\.android\spotskip-community`. Keep the same signing key for updates. The optional Windows helper checks the installed APK against the exact build it came with.

## Setup and limits

For optional desktop installation, connect only one authorized Android USB device and run the following command.

```sh
adb -d install -r --user 0 out/SpotSkip.apk
```

- **USB mode**. Run the matching Restore.exe to start the helper. Repeat after reboot.
- **Test**. While playing locally, tap **测试跳过**. This restarts Spotify and may change the track or queue. A 45-second cooldown applies. Background recovery can open the player if other methods fail.

The app UI is in Chinese. Detection relies on Spotify metadata and some device-specific behavior. On an Android 16 development device, a separately signed 1.3 build switched to the standby on cellular data and restored the primary helper after Wi-Fi returned. Live ad handling is unverified.

## Security

Android notification access is broad. The app filters for Spotify playback and does not store song titles. Automatic recovery uses a powerful system-settings grant, local network discovery, Android Keystore and a paired debugging connection to localhost. The helper runs with shell privileges. Use only trusted networks and computers. Check that wireless debugging is off after recovery. This code has not had an independent security audit.

To stop, disable automatic recovery, tap **关闭辅助服务**, and forget SpotSkip in Wireless debugging. Revoke notification access and uninstall the app. Reboot if a helper remains. See [SECURITY.md](SECURITY.md) for more detail.
