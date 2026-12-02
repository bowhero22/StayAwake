# StayAwake

**A lightweight, cross-platform alternative to Microsoft PowerToys Awake, Caffeine, and Amphetamine.**

**StayAwake** is a system tray utility for **Windows**, **macOS**, and **Linux** that prevents unwanted display shutdowns and system sleep, featuring countdown timers, process exit monitoring, battery safeguards, and global hotkeys.

Whether you are running a long build, downloading large files, rendering media, or giving a presentation, StayAwake gives you flexible, low-overhead control over your computer's power state directly from the system tray.

Distributed as **native installers and portable binaries** (with a bundled Java runtime—no separate Java installation required) as well as a cross-platform standalone executable **Fat JAR** (`StayAwake-<version>-all.jar`).

---

## Why StayAwake?

Existing sleep-prevention utilities tend to force a trade-off between platform availability and automation features:

- **Microsoft PowerToys Awake** works well on Windows, but it is Windows-only and lacks process exit monitoring, configurable battery cutoffs, and dedicated global hotkeys.
- **Caffeine** is simple and lightweight, but relies on separate, platform-specific implementations and lacks process monitoring, battery protection, and global shortcuts.
- **Amphetamine** offers rich automation (process triggers, battery rules, hotkeys), but it is closed-source and strictly limited to macOS.
- **Linux workflows** often require manual CLI invocations (`systemd-inhibit`) or desktop-specific applets without unified timer, battery, or process rules.

**StayAwake** brings all of these capabilities together in a single, open-source system tray application that behaves consistently across **Windows**, **macOS**, and **Linux**.

### Feature Comparison

| Feature | StayAwake | PowerToys Awake | Caffeine | Amphetamine |
| :--- | :---: | :---: | :---: | :---: |
| **Supported Platforms** | **Windows, macOS, Linux** | Windows only | macOS *(separate 3rd-party ports on Win/Linux)* | macOS only |
| **Display & System Sleep Prevention** | **Yes** | Yes | Yes | Yes |
| **Timed / Countdown Mode** | **Yes** | Yes | Yes | Yes |
| **Process Exit Monitoring** | **Yes** | No | No | Yes *(via Triggers)* |
| **Battery Threshold Safeguard** | **Yes** *(with override prompt)* | No | No | Yes |
| **Global Hotkeys** | **Yes** *(Win, macOS, Linux X11)* | No | No | Yes |
| **Launch at Login (Auto-Start)** | **Yes** | Yes | Yes | Yes |
| **Portable / No-Install Option** | **Yes** *(Portable archives & Fat JAR)* | No | Varies by port | No *(App Store only)* |
| **Open Source** | **Yes** *(The Unlicense)* | Yes *(MIT)* | No *(Proprietary)* | No *(Proprietary)* |

---

## Features

### Flexible Awake Modes

StayAwake provides three ways to control your computer's sleep behavior.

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

### Additional Features

- **System Tray Integration** — Control sleep prevention directly from the system tray without keeping a conventional application window open.
- **Display & System Sleep Prevention** — Prevent both display idle shutdown and system sleep while active.
- **Countdown Timer** — Configure a duration and let StayAwake automatically deactivate when the timer expires.
- **Process Exit Monitoring** — Automatically release sleep prevention when a selected process terminates.
- **Battery Safeguard** — Automatically disable or restrict sleep prevention when battery charge reaches a configurable threshold.
- **Battery Warning Override** — Explicitly confirm continued operation when the battery threshold is reached.
- **Global Hotkeys** — Control sleep prevention using configurable system-wide keyboard shortcuts.
- **Automatic Startup** — Optionally launch StayAwake when you log in to your operating system.
- **Persistent Configuration** — Save preferences, including theme, language, hotkeys, timer settings, and battery rules.
- **Cross-Platform Support** — Native power-management integration for Windows, macOS, and Linux.

---

## Screenshots

| System Tray Icon | Tray Menu & Timer Mode |
| :---: | :---: |
| ![System Tray Icon](.github/assets/trayicon.png) | ![Tray Menu & Timer Mode](.github/assets/timermode.png) |

| Process Monitoring | General Settings |
| :---: | :---: |
| ![Process Monitoring](.github/assets/watchprocess.png) | ![General Settings](.github/assets/settings_general.png) |

| Battery Safeguard | Live Status |
| :---: | :---: |
| ![Battery Safeguard](.github/assets/batterysafeguard.png) | ![Live Status](.github/assets/settings_status.png) |

---

## Download & Installation

Download the latest release assets from the [GitHub Releases](../../releases) page.

### Option 1: Native Installers & Portable Binaries (Recommended — No Java Required)

Native packages include an embedded Java runtime built with `jpackage`, so you do **not** need Java installed on your system.

| Platform | Architecture | Installer / Package | Portable Archive |
| :--- | :--- | :--- | :--- |
| **Windows** | `x64` | `StayAwake-<version>.msi` | `StayAwake-<version>-windows-x64.zip` |
| **macOS** | Apple Silicon (`arm64`) | `StayAwake-<version>.dmg` | `StayAwake-<version>-macos-arm64.zip` |
| **Linux** | `x64` (`amd64`) | `stayawake_<version>-1_amd64.deb`<br>`stayawake-<version>-1.x86_64.rpm` | `StayAwake-<version>-linux-x64.tar.gz` |

- **Windows:** Run the `.msi` installer (supports custom install directory and Start Menu shortcut), or extract the `.zip` archive and launch `StayAwake.exe`.
- **macOS:** Open the `.dmg` image (or extract the `.zip` archive) and move `StayAwake.app` to `/Applications`. *(See [macOS Setup & Notes](#macos-setup--notes) for first-run Gatekeeper instructions.)*
- **Linux:** Install the `.deb` or `.rpm` package for desktop menu integration, or extract the `.tar.gz` archive and run `StayAwake/bin/StayAwake`.

---

### Option 2: Standalone Fat JAR (Cross-Platform / Intel Mac / Other Architectures)

If you use an Intel Mac (`x86_64`), Linux `arm64`, or prefer running StayAwake on an existing JDK, use the standalone `StayAwake-<version>-all.jar`.

#### 1. Java Runtime Requirements

- Requires **Java 21 or later** with desktop GUI (`java.desktop` / AWT / Swing) support.
- **Note:** Headless JRE builds (such as `openjdk-21-jre-headless` on Linux) do not include `SystemTray` support and cannot run StayAwake.

Verify your Java version:

```bash
java -version
```

#### 2. Launching the JAR

**Standard launch (macOS / Linux / Windows):**

```bash
java -jar StayAwake-<version>-all.jar
```

**Windows background launch (without keeping a terminal window open):**

```powershell
javaw -jar StayAwake-<version>-all.jar
```

Double-clicking `StayAwake-<version>-all.jar` in Windows File Explorer also uses `javaw.exe` if `.jar` files are associated with Java.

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

### 1. SmartScreen & Windows Defender / Antivirus False Positives

- **SmartScreen:** Because the `.msi` installer and `StayAwake.exe` are not signed with a commercial Authenticode certificate, Windows SmartScreen may show a *"Windows protected your PC"* prompt on first launch. Click **More info** → **Run anyway** if you trust the download source.
- **Antivirus False Positives:** StayAwake bundles `JNativeHook` to listen for global hotkeys. Because `JNativeHook` extracts and loads a native DLL to capture global keystrokes, Windows Defender or third-party antivirus software may occasionally flag it as a keylogger and block the hotkey listener.

If this happens:

1. Open **Windows Security** → **Virus & threat protection** → **Manage settings**.
2. Under **Exclusions**, click **Add or remove exclusions**.
3. Add the StayAwake installation directory (e.g., `C:\Program Files\StayAwake`) or the folder containing `StayAwake-<version>-all.jar`.

Only create an exclusion if you have verified the application's origin and trust its contents.

### 2. Always Showing the System Tray Icon

If the tray icon is hidden in the taskbar overflow menu (`^`), drag it directly onto the taskbar, or open:

**Settings → Personalization → Taskbar → Other system tray icons**

- **Native App (`.msi` / `.zip`):** Switch **StayAwake** (`StayAwake.exe`) to **On**.
- **Fat JAR:** Windows groups the tray icon under the Java executable—switch **Java(TM) Platform SE binary** (`javaw.exe`) to **On**.

### 3. Verifying Sleep Prevention

While sleep prevention is active, open an **Administrator** PowerShell or Command Prompt and run:

```powershell
powercfg /requests
```

- Confirm that `StayAwake.exe` (native build) or `java.exe` / `javaw.exe` (Fat JAR) appears under both `DISPLAY` and `SYSTEM`.
- Disabling sleep prevention or exiting StayAwake removes the entries immediately.

---

## macOS Setup & Notes

### 1. Menu Bar Behavior

StayAwake sets `apple.awt.UIElement=true` at startup so it runs as a menu bar utility without cluttering the Dock.

### 2. Gatekeeper & Quarantine Removal (First Launch)

Prebuilt macOS releases (`StayAwake-<version>.dmg` and `StayAwake-<version>-macos-arm64.zip`) are ad-hoc signed (`codesign --sign -`) rather than notarized with an Apple Developer ID.

When downloaded from a browser, macOS Gatekeeper may warn that the app cannot be opened or block `JNativeHook` from loading its native `.dylib`.

**For the Native App (`StayAwake.app`):**

Clear the quarantine attribute after moving `StayAwake.app` to `/Applications`:

```bash
xattr -cr /Applications/StayAwake.app
```

Alternatively, right-click `StayAwake.app` in Finder and choose **Open**, or go to **System Settings → Privacy & Security** and click **Open Anyway**.

**For the Standalone Fat JAR:**

```bash
xattr -d com.apple.quarantine StayAwake-<version>-all.jar
```

### 3. Required Permissions for Global Hotkeys (Mandatory)

macOS blocks global keyboard listeners unless explicit privacy permissions are granted to the host process.

1. Open **System Settings** → **Privacy & Security**.
2. Enable the application under both:
   - **Accessibility**
   - **Input Monitoring**
3. Authorize the appropriate executable:
   - **When using the Native App (`StayAwake.app`):** Add **StayAwake** (`/Applications/StayAwake.app`) to both **Accessibility** and **Input Monitoring**.
     > **Note on App Updates:** Because releases are ad-hoc signed, updating `StayAwake.app` to a new version changes its code signature hash. If global hotkeys stop working after an update, remove `StayAwake` (using the `-` button) or toggle it off and back on in both **Accessibility** and **Input Monitoring**, then restart the app.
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
| Sleep Prevention (`systemd-inhibit`) | Supported | Supported |
| System Tray Icon | Supported | Extension required (GNOME) |
| Global Hotkeys (`JNativeHook`) | Supported | **Not Supported** |
| AWT Robot Fallback | Supported | **Not Supported** |

**Wayland Users:** Sleep prevention and tray menu controls work normally, but global hotkeys are unavailable because Wayland restricts global keyboard capture.

If global hotkeys are required, select an **X11 (Xorg)** session at your display manager login screen.

Check your current session type:

```bash
echo $XDG_SESSION_TYPE
```

### 2. Package Installation & Enabling System Tray Icons on GNOME

**Installing Native Packages (includes bundled Java runtime):**

```bash
# Debian / Ubuntu
sudo apt install ./stayawake_<version>-1_amd64.deb

# Fedora / RHEL
sudo dnf install ./stayawake-<version>-1.x86_64.rpm
```

*(If running the standalone Fat JAR instead, install `openjdk-21-jre` on Debian/Ubuntu or `java-21-openjdk` on Fedora.)*

**Enabling Tray Icons on GNOME:**

Modern GNOME desktops (such as Ubuntu) hide AppIndicator tray icons by default. Install the AppIndicator extension if the tray icon does not appear:

```bash
# Ubuntu / Debian
sudo apt update && sudo apt install gnome-shell-extension-appindicator

# Fedora
sudo dnf install gnome-shell-extension-appindicator
```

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

If you move or rename the application directory or JAR file later, toggle Auto-Start **off** and back **on** in Settings to update the startup entry.

### Quick Troubleshooting Checklist

| Symptom | Resolution |
| :--- | :--- |
| App exits immediately on launch without opening a tray icon | Another instance may already be running (`~/.stayawake/app.lock`), or—if running the Fat JAR—your JRE may be a headless build without GUI support. Check `~/.stayawake/logs/stayawake.log`. |
| macOS blocks opening `StayAwake.app` | Run `xattr -cr /Applications/StayAwake.app` in Terminal or right-click the app and select **Open**. |
| Global hotkeys do not trigger | **Windows:** Check antivirus exclusions. **macOS:** Enable both Accessibility and Input Monitoring for `StayAwake.app` (or Terminal / Java binary) and re-toggle permissions after updates, then restart. **Linux:** Verify that your session uses X11. |
| System tray icon is invisible | **Windows:** Unhide `StayAwake.exe` (or `javaw.exe` for Fat JAR) in Taskbar system tray settings. **Linux (GNOME):** Install and enable `gnome-shell-extension-appindicator`, then log in again. |
| Auto-Start fails to register or fails on reboot | Ensure the native app or `.jar` path has not changed since enabling Auto-Start, and toggle Auto-Start off and back on to refresh the path. |

---

## License & Third-Party Notices

- **Project License:** StayAwake is released into the public domain under [The Unlicense](LICENSE).
- **Third-Party Libraries:** This project bundles open-source libraries including FlatLaf, RxJava 3, JNA, JNativeHook, Jackson, SLF4J, and Logback. Full copyright notices and license details are listed in [THIRD-PARTY-LICENSES.txt](THIRD-PARTY-LICENSES.txt) and bundled inside `META-INF/THIRD-PARTY-LICENSES.txt` within the packaged JAR.
