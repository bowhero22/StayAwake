# StayAwake

**A lightweight, cross-platform alternative to Microsoft PowerToys Awake, Caffeine, and Amphetamine.**

![Build](https://img.shields.io/badge/build-passing-2EA44F?style=flat-square)
![Platforms](https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Linux-0078D4?style=flat-square)
![Java](https://img.shields.io/badge/Java-21%2B-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
![License](https://img.shields.io/badge/license-The%20Unlicense-2EA44F?style=flat-square)

**StayAwake** is a system tray utility for **Windows**, **macOS**, and **Linux** that prevents unwanted display shutdowns and system sleep—complete with countdown timers, process exit monitoring, battery safeguards, and global hotkeys.

Whether you are running a long build, downloading large files, rendering media, or giving a presentation, StayAwake gives you flexible, low-overhead control over your computer's power state directly from the system tray.

👉 **[Download the Latest Release](../../releases/latest)** *(Package managers, native installers, and portable binaries include a bundled Java runtime—no separate Java installation required.)*

<p align="center">
  <img src=".github/assets/timermode.png" alt="StayAwake System Tray Menu & Timer Mode" width="420" />
</p>

---

## Table of Contents

- [Why StayAwake?](#why-stayawake)
  - [Feature Comparison](#feature-comparison)
  - [How It Works (Under the Hood)](#how-it-works-under-the-hood)
- [Features](#features)
  - [Flexible Awake Modes](#flexible-awake-modes)
  - [Key Highlights](#key-highlights)
- [Screenshots](#screenshots)
- [Download & Installation](#download--installation)
  - [Windows](#windows)
  - [macOS](#macos)
  - [Linux](#linux)
  - [Standalone Fat JAR (Cross-Platform)](#standalone-fat-jar-cross-platform)
  - [Building from Source](#building-from-source-optional)
  - [Data, Logs & Single-Instance Lock](#data-logs--single-instance-lock)
- [Windows Setup & Notes](#windows-setup--notes)
- [macOS Setup & Notes](#macos-setup--notes)
- [Linux Setup & Notes](#linux-setup--notes)
- [General Features & Troubleshooting (FAQ)](#general-features--troubleshooting-faq)
  - [Battery Safeguard & Warning Override](#battery-safeguard--warning-override)
  - [Auto-Start Path Requirements](#auto-start-path-requirements)
  - [Quick Troubleshooting Checklist](#quick-troubleshooting-checklist)
- [License & Third-Party Notices](#license--third-party-notices)

---

## Why StayAwake?

Existing sleep-prevention utilities tend to force a trade-off between operating system support and automation features:

- **Microsoft PowerToys Awake** works well on Windows, but it is Windows-only and lacks process exit monitoring, configurable battery cutoffs, and dedicated global hotkeys.
- **Caffeine** is simple and lightweight, but relies on separate, platform-specific implementations and lacks process monitoring, battery protection, and global shortcuts.
- **Amphetamine** offers rich automation (process triggers, battery rules, hotkeys), but it is closed-source and strictly limited to macOS.
- **Linux workflows** often require manual CLI invocations (`systemd-inhibit`) or desktop-specific applets without unified timer, battery, or process rules.

**StayAwake** brings all of these capabilities together in a single, open-source system tray application that behaves consistently across **Windows**, **macOS**, and **Linux**.

### Feature Comparison

| Feature | StayAwake | PowerToys Awake | Caffeine | Amphetamine |
| :--- | :---: | :---: | :---: | :---: |
| **Supported Platforms** | **Windows, macOS, Linux** | Windows only | macOS *(3rd-party ports on Win/Linux)* | macOS only |
| **Native OS Power APIs** | ✅ | ✅ | ✅ | ✅ |
| **Display & System Sleep Prevention** | ✅ | ✅ | ✅ | ✅ |
| **Timed / Countdown Mode** | ✅ | ✅ | ✅ | ✅ |
| **Process Exit Monitoring** | ✅ | ❌ | ❌ | ✅ *(via Triggers)* |
| **Battery Threshold Safeguard** | ✅ *(with override prompt)* | ❌ | ❌ | ✅ |
| **Global Hotkeys** | ✅ *(Win, macOS, Linux X11)* | ❌ | ❌ | ✅ |
| **Launch at Login (Auto-Start)** | ✅ | ✅ | ✅ | ✅ |
| **Portable / No-Install Option** | ✅ *(Portable archives & Fat JAR)* | ❌ | ⚠️ *(Varies by port)* | ❌ *(App Store only)* |
| **Open Source** | ✅ *(The Unlicense)* | ✅ *(MIT)* | ❌ *(Proprietary)* | ❌ *(Proprietary)* |

### How It Works (Under the Hood)

StayAwake prioritizes official operating-system power management APIs rather than relying on cursor macros:

| Operating System | Primary Native Mechanism | Automatic Fallback |
| :--- | :--- | :--- |
| **Windows** | `SetThreadExecutionState` (`DISPLAY` & `SYSTEM` requests) | `java.awt.Robot` micro-movement |
| **macOS** | `IOPMAssertionCreateWithName` (`PreventUserIdleDisplaySleep` & `PreventUserIdleSystemSleep`) | `java.awt.Robot` micro-movement |
| **Linux** | `systemd-inhibit` (pipe-bound sleep inhibitor lock) | `java.awt.Robot` micro-movement (X11) |

- **Non-Intrusive `Robot` Fallback:** If a native OS power API call fails or is restricted in a given environment, StayAwake automatically falls back to a subtle `java.awt.Robot` micro-movement (0–1 px) to keep the session active without interfering with your mouse cursor, typing, or active applications.

---

## Features

### Flexible Awake Modes

StayAwake provides three ways to control your computer's sleep behavior:

- **Manual Mode**
  - Toggle sleep prevention on or off whenever needed.
  - Keep your system awake indefinitely until manually disabled or the application exits.
  - Ideal for presentations, extended work sessions, and general-purpose use.

- **Timed Mode**
  - Prevent system sleep and display shutdown for a specified duration.
  - Automatically disable sleep prevention when the countdown expires.
  - Ideal for downloads, installations, file transfers, and other time-limited tasks.

- **Process Monitoring Mode**
  - Keep your computer awake until a specified process terminates.
  - Automatically disable sleep prevention when the monitored process exits.
  - Ideal for rendering, compilation, encoding, backups, and other long-running operations.

### Key Highlights

- **System Tray Integration** — Control sleep prevention directly from the system tray without keeping a conventional application window open.
- **Display & System Sleep Prevention** — Prevent both display idle shutdown and system sleep while active.
- **Battery Safeguard & Warning Override** — Automatically disable or block sleep prevention when battery charge drops to a configurable threshold, with an explicit override option when needed.
- **Global Hotkeys** — Toggle sleep prevention from anywhere using configurable system-wide keyboard shortcuts.
- **Modern UI with Light & Dark Themes** — Clean desktop interface powered by FlatLaf with customizable theme preferences.
- **Multi-Language Support** — Switch interface languages directly in Settings.
- **Automatic Startup** — Optionally launch StayAwake when you log in to your operating system.
- **Single-Instance Lock & Persistent Config** — Prevents duplicate background processes and saves all preferences locally.

---

## Screenshots

| System Tray Icon | Process Monitoring |
| :---: | :---: |
| ![System Tray Icon](.github/assets/trayicon.png) | ![Process Monitoring](.github/assets/watchprocess.png) |

<details>
<summary><strong>More Screenshots (Settings, Battery Safeguard & Live Status)</strong></summary>

<br>

| General Settings | Battery Safeguard | Live Status |
| :---: | :---: | :---: |
| ![General Settings](.github/assets/settings_general.png) | ![Battery Safeguard](.github/assets/batterysafeguard.png) | ![Live Status](.github/assets/settings_status.png) |

</details>

---

## Download & Installation

All native distributions (package managers, installers, and portable archives) include a bundled Java runtime built with `jpackage`—**no separate Java installation is required**.

| Platform | Architecture | Package Manager (Recommended) | Direct Installer / Package | Portable Archive |
| :--- | :--- | :--- | :--- | :--- |
| **Windows** | `x64` | **Winget** / **Scoop** | `StayAwake-<version>.msi` | `StayAwake-<version>-windows-x64.zip` |
| **macOS** | Apple Silicon (`arm64`) | **Homebrew Cask** | `StayAwake-<version>.dmg` | `StayAwake-<version>-macos-arm64.zip` |
| **Linux** | `x64` (`amd64`) | **AUR** (`stayawake-bin`) | `stayawake_<version>-1_amd64.deb`<br>`stayawake-<version>-1.x86_64.rpm` | `StayAwake-<version>-linux-x64.tar.gz` |
| **Other** | Intel Mac / Linux `arm64` / Any | — | — | `StayAwake-<version>-all.jar` *(Requires Java 21+)* |

All direct download files are available on the **[GitHub Releases](../../releases/latest)** page.

---

### Windows

**1. Winget (Recommended):**

```powershell
winget install bowhero22.StayAwake
```

**2. Scoop:**

```powershell
scoop bucket add bowhero22 [https://github.com/bowhero22/scoop-bucket](https://github.com/bowhero22/scoop-bucket)
scoop install stayawake
```

**3. MSI Installer or Portable ZIP:**

- **Installer:** Download `StayAwake-<version>.msi` from [GitHub Releases](../../releases/latest) and run it (supports custom install directory and Start Menu shortcut).
- **Portable:** Download `StayAwake-<version>-windows-x64.zip`, extract it to a permanent folder, and launch `StayAwake.exe`.

---

### macOS

*(Native builds target Apple Silicon `arm64`. For Intel Macs `x86_64`, use the [Standalone Fat JAR](#standalone-fat-jar-cross-platform).)*

**1. Homebrew Cask (Recommended):**

```bash
brew install --cask bowhero22/tap/stayawake
```

> **Tip:** Add `--no-quarantine` (`brew install --cask --no-quarantine bowhero22/tap/stayawake`) to skip macOS Gatekeeper quarantine prompts on first launch.

**2. DMG Disk Image or Portable ZIP:**

- **DMG:** Download `StayAwake-<version>.dmg` from [GitHub Releases](../../releases/latest), open it, and drag `StayAwake.app` into `/Applications`.
- **Portable ZIP:** Download `StayAwake-<version>-macos-arm64.zip`, extract it, and move `StayAwake.app` to `/Applications`.

*(See [macOS Setup & Notes](#macos-setup--notes) for first-run Gatekeeper instructions and global hotkey permissions.)*

---

### Linux

*(Native builds target `x64` / `amd64`. For `arm64` or other architectures, use the [Standalone Fat JAR](#standalone-fat-jar-cross-platform).)*

**1. Arch Linux (AUR):**

```bash
yay -S stayawake-bin
# or
paru -S stayawake-bin
```

**2. Debian / Ubuntu (`.deb`):**

Download `stayawake_<version>-1_amd64.deb` from [GitHub Releases](../../releases/latest) and install it:

```bash
sudo apt install ./stayawake_<version>-1_amd64.deb
```

**3. Fedora / RHEL (`.rpm`):**

Download `stayawake-<version>-1.x86_64.rpm` from [GitHub Releases](../../releases/latest) and install it:

```bash
sudo dnf install ./stayawake-<version>-1.x86_64.rpm
```

**4. Portable Archive (`.tar.gz` — Any Distro):**

Download `StayAwake-<version>-linux-x64.tar.gz` from [GitHub Releases](../../releases/latest), extract it, and run the launcher:

```bash
tar -xzf StayAwake-<version>-linux-x64.tar.gz
./StayAwake/bin/StayAwake
```

*(GNOME users: see [Linux Setup & Notes](#linux-setup--notes) to enable system tray icons.)*

---

### Standalone Fat JAR (Cross-Platform)

Use `StayAwake-<version>-all.jar` from [GitHub Releases](../../releases/latest) if you are on an Intel Mac (`x86_64`), Linux `arm64`, or prefer running StayAwake on an existing JDK.

#### 1. Java Runtime Requirements

- Requires **Java 21 or later** with desktop GUI (`java.desktop` / AWT / Swing) support.
- **Note:** Headless JRE builds (such as `openjdk-21-jre-headless` on Linux) do not include `SystemTray` support and cannot run StayAwake.

Verify your Java version:

```bash
java -version
```

#### 2. Launching the JAR

*(Replace `1.0.0` in the examples below with your downloaded version.)*

**Standard launch (macOS / Linux / Windows):**

```bash
java -jar StayAwake-1.0.0-all.jar
```

**Windows background launch (without keeping a terminal window open):**

```powershell
javaw -jar StayAwake-1.0.0-all.jar
```

Double-clicking `StayAwake-1.0.0-all.jar` in Windows File Explorer also uses `javaw.exe` if `.jar` files are associated with Java.

---

### Building from Source (Optional)

```bash
./gradlew clean test shadowJar
```

The runnable fat JAR is generated at:

```text
build/libs/StayAwake-<version>-all.jar
```

---

### Data, Logs & Single-Instance Lock

Configuration and application data are stored in `~/.stayawake/`.

On Windows:

```text
%USERPROFILE%\.stayawake\
```

| File / Directory | Description |
| :--- | :--- |
| `config.json` | Saved preferences, including theme, language, hotkeys, timer, and battery rules |
| `logs/stayawake.log` | Rolling application logs |
| `app.lock` | OS-level file lock preventing multiple instances from running simultaneously |

---

## Windows Setup & Notes

### 1. Always Showing the System Tray Icon

If the tray icon is hidden in the taskbar overflow menu (`^`), drag it directly onto the taskbar, or open:

**Settings → Personalization → Taskbar → Other system tray icons**

- **Native App (Winget / Scoop / `.msi` / `.zip`):** Switch **StayAwake** (`StayAwake.exe`) to **On**.
- **Fat JAR:** Windows groups the tray icon under the Java executable—switch **Java(TM) Platform SE binary** (`javaw.exe`) to **On**.

### 2. Verifying Sleep Prevention

While sleep prevention is active, open an **Administrator** PowerShell or Command Prompt and run:

```powershell
powercfg /requests
```

- Confirm that `StayAwake.exe` (native build) or `java.exe` / `javaw.exe` (Fat JAR) appears under both `DISPLAY` and `SYSTEM`.
- Disabling sleep prevention or exiting StayAwake removes the entries immediately.

<details>
<summary><strong>SmartScreen & Antivirus False-Positive Notes</strong></summary>

<br>

- **SmartScreen:** Because the `.msi` installer (published by `bowhero22`) and `StayAwake.exe` are open-source community builds not signed with a commercial Authenticode certificate, Windows SmartScreen may display a *"Windows protected your PC"* prompt on first launch. Click **More info** → **Run anyway** if you downloaded the release from the official repository or Winget/Scoop.
- **Antivirus False Positives (`JNativeHook`):** StayAwake is 100% open source and bundles `JNativeHook` solely to listen for your configured global hotkeys. Because `JNativeHook` loads a native DLL to capture global keystrokes, Windows Defender or third-party antivirus software may occasionally flag it as a keylogger and block the hotkey listener.

If global hotkeys are blocked by your antivirus:

1. Open **Windows Security** → **Virus & threat protection** → **Manage settings**.
2. Under **Exclusions**, click **Add or remove exclusions**.
3. Add the StayAwake installation directory (e.g., `C:\Program Files\StayAwake`, `%USERPROFILE%\scoop\apps\stayawake\current`, or the folder containing `StayAwake-<version>-all.jar`).

Only create an exclusion if you have verified the application's origin and trust its contents.

</details>

---

## macOS Setup & Notes

### 1. Menu Bar Behavior

StayAwake sets `apple.awt.UIElement=true` at startup so it runs cleanly as a menu bar utility without cluttering the Dock.

### 2. First-Launch Gatekeeper & Quarantine Removal

Prebuilt macOS releases (`StayAwake-<version>.dmg`, `StayAwake-<version>-macos-arm64.zip`, and the Homebrew Cask) are ad-hoc signed (`codesign --sign -`) rather than notarized with a paid Apple Developer ID.

When downloaded from a browser or Homebrew, macOS Gatekeeper may warn that the app cannot be opened or block `JNativeHook` from loading its native `.dylib`.

**When installing via Homebrew:**

```bash
brew install --cask --no-quarantine bowhero22/tap/stayawake
```

**For the Native App (`StayAwake.app`):**

Clear the quarantine attribute after moving `StayAwake.app` to `/Applications` (or after installing via Homebrew without `--no-quarantine`):

```bash
xattr -cr /Applications/StayAwake.app
```

Alternatively, right-click `StayAwake.app` in Finder and choose **Open**, or go to **System Settings → Privacy & Security** and click **Open Anyway**.

**For the Standalone Fat JAR:**

```bash
xattr -d com.apple.quarantine StayAwake-1.0.0-all.jar
```

### 3. Required Permissions for Global Hotkeys (Mandatory)

macOS blocks global keyboard listeners unless explicit privacy permissions are granted to the host process.

1. Open **System Settings** → **Privacy & Security**.
2. Enable the application under both:
   - **Accessibility**
   - **Input Monitoring**
3. Authorize the appropriate executable:
   - **When using the Native App (`StayAwake.app`):** Add **StayAwake** (`/Applications/StayAwake.app`) to both **Accessibility** and **Input Monitoring**.
     > **Note on App Updates:** Because releases are ad-hoc signed, updating `StayAwake.app` to a new version (including via `brew upgrade`) changes its code signature hash. If global hotkeys stop working after an update, remove `StayAwake` (using the `-` button) or toggle it off and back on in both **Accessibility** and **Input Monitoring**, then restart the app.
   - **When running the Fat JAR via Terminal:** Authorize your terminal application (`Terminal.app`, `iTerm.app`, etc.).
   - **When running the Fat JAR with Auto-Start (`LaunchAgents`):** macOS `launchd` invokes the `java` binary directly (`$JAVA_HOME/bin/java`). Add that `java` binary to both **Accessibility** and **Input Monitoring**.
4. Completely restart StayAwake after changing permissions.

### 4. Verifying Sleep Prevention

Run the following command in Terminal while StayAwake is active:

```bash
pmset -g assertions
```

Confirm active assertions appear for:

- `PreventUserIdleDisplaySleep`
- `PreventUserIdleSystemSleep`

---

## Linux Setup & Notes

### 1. X11 vs. Wayland Session Limitations

| Feature | X11 | Wayland |
| :--- | :---: | :---: |
| Sleep Prevention (`systemd-inhibit`) | ✅ Supported | ✅ Supported |
| System Tray Icon | ✅ Supported | ⚠️ Extension required (GNOME) |
| Global Hotkeys (`JNativeHook`) | ✅ Supported | ❌ Not Supported |
| AWT `Robot` Fallback | ✅ Supported | ❌ Not Supported |

**Wayland Users:** Sleep prevention via `systemd-inhibit` and tray menu controls work normally, but global hotkeys and the `java.awt.Robot` micro-movement fallback (used only when a native power API call fails) are unavailable because Wayland restricts synthetic input and global keyboard capture.

If global hotkeys are required, select an **X11 (Xorg)** session at your display manager login screen.

Check your current session type:

```bash
echo $XDG_SESSION_TYPE
```

### 2. Enabling System Tray Icons on GNOME

Modern GNOME desktops (such as Ubuntu) hide AppIndicator tray icons by default. Install the AppIndicator extension if the tray icon does not appear:

```bash
# Ubuntu / Debian
sudo apt update && sudo apt install gnome-shell-extension-appindicator

# Fedora
sudo dnf install gnome-shell-extension-appindicator

# Arch Linux
sudo pacman -S gnome-shell-extension-appindicator
```

*(If running the standalone Fat JAR instead of a native package, also ensure a full desktop JRE is installed: `openjdk-21-jre` on Debian/Ubuntu, `java-21-openjdk` on Fedora, or `jre21-openjdk` on Arch Linux.)*

After installing the extension:

1. Log out and log back in.
2. Open the **Extensions** application.
3. Enable **AppIndicator and KStatusNotifierItem Support**.

### 3. Verifying Sleep Prevention

```bash
systemd-inhibit --list
```

Confirm that `StayAwake` is listed under the `WHO` column.

StayAwake binds the inhibitor lifetime to an open pipe. Even if the JVM terminates abruptly (`kill -9`), the kernel closes the pipe and `systemd` immediately releases the sleep lock.

---

## General Features & Troubleshooting (FAQ)

### Battery Safeguard & Warning Override

- When running on battery power, StayAwake automatically disables sleep prevention when the charge drops to or below the configured threshold (or blocks activation if strict blocking is enabled).
- If you explicitly confirm the low-battery warning dialog to **Keep Awake Anyway**, StayAwake remembers your override and keeps sleep prevention active until AC power is connected or sleep prevention is manually disabled.

### Auto-Start Path Requirements

Enabling **Launch automatically at system startup** in Settings registers the current executable path (either the native `StayAwake` launcher or `java` / `javaw.exe` with the absolute path to `StayAwake-<version>-all.jar`).

| Operating System | Startup Registration |
| :--- | :--- |
| Windows | `HKCU\Software\Microsoft\Windows\CurrentVersion\Run` |
| macOS | `~/Library/LaunchAgents/com.stayawake.app.plist` |
| Linux | `~/.config/autostart/stayawake.desktop` or `$XDG_CONFIG_HOME/autostart/stayawake.desktop` |

**Important:** Place portable binaries or `StayAwake-<version>-all.jar` in a permanent directory before enabling Auto-Start.

If you move or rename the application directory or JAR file later (or switch between installation methods), toggle Auto-Start **off** and back **on** in Settings to update the startup entry.

### Quick Troubleshooting Checklist

| Symptom | Resolution |
| :--- | :--- |
| App exits immediately on launch without opening a tray icon | Another instance may already be running (`~/.stayawake/app.lock`), or—if running the Fat JAR—your JRE may be a headless build without GUI support. Check `~/.stayawake/logs/stayawake.log`. |
| macOS blocks opening `StayAwake.app` | Install with `brew install --cask --no-quarantine bowhero22/tap/stayawake`, run `xattr -cr /Applications/StayAwake.app` in Terminal, or right-click the app and select **Open**. |
| Global hotkeys do not trigger | **Windows:** Check antivirus exclusions. **macOS:** Enable both Accessibility and Input Monitoring for `StayAwake.app` (or Terminal / Java binary) and re-toggle permissions after updates, then restart. **Linux:** Verify that your session uses X11. |
| System tray icon is invisible | **Windows:** Unhide `StayAwake.exe` (or `javaw.exe` for Fat JAR) in Taskbar system tray settings. **Linux (GNOME):** Install and enable `gnome-shell-extension-appindicator`, then log in again. |
| Auto-Start fails to register or fails on reboot | Ensure the native app or `.jar` path has not changed since enabling Auto-Start, and toggle Auto-Start off and back on to refresh the path. |

---

## License & Third-Party Notices

- **Project License:** StayAwake is released into the public domain under [The Unlicense](LICENSE).
- **Third-Party Libraries:** This project bundles open-source libraries including FlatLaf, RxJava 3, JNA, JNativeHook, Jackson, SLF4J, and Logback. Full copyright notices and license details are listed in [THIRD-PARTY-LICENSES.txt](THIRD-PARTY-LICENSES.txt) and bundled inside `META-INF/THIRD-PARTY-LICENSES.txt` within the packaged JAR.
