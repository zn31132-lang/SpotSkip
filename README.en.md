# SpotSkip · 轻跳

[中文](README.md) · [Source license](LICENSE) · [Dependencies](NOTICE.md)

An experimental Android companion for Spotify. It watches local playback, detects ad metadata, then tries to restart the player and resume music. It does not modify the Spotify APK or require Hush or Shizuku.

> [!WARNING]
> The [Spotify User Guidelines](https://www.spotify.com/legal/user-guidelines/) prohibit bypassing or blocking ads, including creating or distributing tools designed to do so. Violations may result in account suspension or termination. This is an independent project with no affiliation to Spotify.

## Install the release APK

[Download SpotSkip for ARM64](https://github.com/zn31132-lang/SpotSkip/releases/latest/download/SpotSkip-arm64.apk) · [Release notes and checksum](https://github.com/zn31132-lang/SpotSkip/releases/latest)

Install the APK on an ARM64 phone running Android 12 or newer in the primary profile. The UI is in Chinese. Allow notifications and notification access. A different signing key prevents installing over an existing build. Removing a previous build clears its settings and pairing.

Full functionality requires one-time setup using a trusted computer with Android Platform Tools. Review the security notes below. Connect the phone by USB, authorize USB debugging, then follow **Optional automatic recovery** below, including the settings grant. After pairing, wait for **自动跳过已就绪** and disconnect. The USB-only Restore.exe is for matching self-builds.

## Build from source

Use Windows x64, PowerShell 7.2+, JDK 17, the .NET Framework 4.x compiler, Android SDK Platform 35, Build Tools 35.0.0 and Platform Tools. Set `ANDROID_HOME` to the SDK directory. Add the JDK tools to PATH.

```powershell
pwsh -File .\build.ps1
```

The script runs the detection tests, downloads and verifies the pinned dependencies, and creates `out\SpotSkip.apk` and `out\Restore.exe`. Keys are local to the Windows user under `%USERPROFILE%\.android\spotskip-community`. Keep the same signing key for updates. The optional Windows helper checks the installed APK against the exact build it came with.

## Setup and limits

Use an ARM64 phone running Android 12 or later, in its primary user profile. Install your build with Android Platform Tools and allow notification access in Android settings. Keep only one USB device attached.

```sh
adb -d install -r --user 0 out/SpotSkip.apk
```

- **USB mode**. Run the matching Restore.exe to start the helper. Repeat after reboot.
- **Optional automatic recovery**. Review the permissions below. Grant the settings permission with the command below, then tap **首次配对并开启**. In Android's Wireless debugging settings choose pairing by code. Leave that dialog open and enter the code directly into the SpotSkip notification. Keep USB debugging enabled. After reboot, unlock once and connect to trusted Wi-Fi.
- **Test**. While playing locally, tap **测试跳过**. This restarts Spotify and may change the track or queue. A 45-second cooldown applies. Background recovery can open the player if other methods fail.

```sh
adb -d shell pm grant --user 0 local.spotskip android.permission.WRITE_SECURE_SETTINGS
```

The app UI is in Chinese. Detection relies on Spotify metadata and some device-specific behavior. Simulated playback recovery and reboot recovery were tested on an Android 16 development device. Live ad handling is unverified.

## Security

Android notification access is broad. The app filters for Spotify playback and does not store song titles. Automatic recovery uses a powerful system-settings grant, local network discovery, Android Keystore and a paired debugging connection to localhost. The helper runs with shell privileges. Use only trusted networks and computers. Check that wireless debugging is off after recovery. This code has not had an independent security audit.

To stop, disable automatic recovery, tap **关闭辅助服务**, and forget SpotSkip in Wireless debugging. Revoke notification access and uninstall the app. Reboot if a helper remains. See [SECURITY.md](SECURITY.md) for more detail.
