# StayAwake

**StayAwake** is a lightweight, cross-platform system tray utility designed to keep your computer awake and prevent unwanted display shutdowns or system sleep.

Whether you're running a long-running task, downloading large files, monitoring a background process, or simply need your computer to stay awake, StayAwake provides flexible control over your system's power state through an intuitive system tray interface.

Available for **Windows**, **macOS**, and **Linux**, StayAwake offers multiple operating modes, configurable timers, process monitoring, battery safeguards, global hotkeys, and automatic startup.

Distributed as a standalone executable fat JAR (`StayAwake-1.0.0-all.jar`).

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

## Requirements & Running the JAR

### 1. Java Runtime

- Requires **Java 21 or later** with desktop GUI (`java.desktop` / AWT / Swing) support.
- **Note:** Headless JRE builds (such as `openjdk-21-jre-headless` on Linux) do not include `SystemTray` support and cannot run StayAwake.

Verify your Java version:

```bash
java -version
```

### 2. Launching the Application

**Standard launch (macOS / Linux / Windows):**

```bash
java -jar StayAwake-1.0.0-all.jar
```

**Windows background launch (without keeping a terminal window open):**

```powershell
javaw -jar StayAwake-1.0.0-all.jar
```

Double-clicking `StayAwake-1.0.0-all.jar` in Windows File Explorer also uses `javaw.exe` if `.jar` files are associated with Java.

### 3. Building the JAR from Source (Optional)

```bash
./gradlew clean shadowJar
```

The runnable fat JAR is generated at:

```text
build/libs/StayAwake-1.0.0-all.jar
```

### 4. Data, Logs & Single-Instance Lock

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

### 1. Windows Defender / Antivirus False Positives

StayAwake bundles `JNativeHook` to listen for global hotkeys. Because `JNativeHook` extracts and loads a native DLL to capture global keystrokes, Windows Defender or third-party antivirus software may occasionally flag it as a keylogger and block the hotkey listener.

If this happens:

1. Open **Windows Security** → **Virus & threat protection** → **Manage settings**.
2. Under **Exclusions**, click **Add or remove exclusions**.
3. Add the folder containing `StayAwake-1.0.0-all.jar`.

Only create an exclusion if you have verified the application's origin and trust its contents.

### 2. Always Showing the System Tray Icon

Because the application runs inside the Java runtime, Windows groups its tray icon under the Java executable (`javaw.exe` / `Java(TM) Platform SE binary`).

If the icon is hidden in the taskbar overflow menu (`^`), drag it directly onto the taskbar, or open:

**Settings → Personalization → Taskbar → Other system tray icons**

Then switch **Java(TM) Platform SE binary** (`javaw.exe`) to **On**.

### 3. Verifying Sleep Prevention

While sleep prevention is active, open an **Administrator** PowerShell or Command Prompt and run:

```powershell
powercfg /requests
```

- Confirm that `java.exe` or `javaw.exe` appears under both `DISPLAY` and `SYSTEM`.
- Disabling sleep prevention or exiting StayAwake removes the entries immediately.

---

## macOS Setup & Notes

### 1. Menu Bar Behavior

StayAwake sets `apple.awt.UIElement=true` at startup so it runs as a menu bar utility without cluttering the Dock.

### 2. Required Permissions for Global Hotkeys (Mandatory)

macOS blocks global keyboard listeners unless explicit privacy permissions are granted to the process running the JAR.

1. Open **System Settings** → **Privacy & Security**.
2. Enable the host executable under both:
   - **Accessibility**
   - **Input Monitoring**
3. Authorize the appropriate executable:
   - **When running via Terminal:** Authorize your terminal application (`Terminal.app`, `iTerm.app`, etc.).
   - **When using Auto-Start (`LaunchAgents`):** macOS `launchd` invokes the `java` binary directly (`$JAVA_HOME/bin/java`). Add that `java` binary to both **Accessibility** and **Input Monitoring**.
4. Completely restart StayAwake after changing permissions.

### 3. Removing the Quarantine Attribute on Downloaded JARs

If you downloaded `StayAwake-1.0.0-all.jar` from a browser, macOS Gatekeeper may block `JNativeHook` from loading its extracted native `.dylib`.

Clear the quarantine attribute before running:

```bash
xattr -d com.apple.quarantine StayAwake-1.0.0-all.jar
```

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

### 2. Enabling System Tray Icons on GNOME

Modern GNOME desktops (such as Ubuntu) hide AppIndicator tray icons by default.

Install the AppIndicator extension if the tray icon does not appear.

**Ubuntu / Debian:**

```bash
sudo apt update
sudo apt install openjdk-21-jre gnome-shell-extension-appindicator
```

**Fedora:**

```bash
sudo dnf install java-21-openjdk gnome-shell-extension-appindicator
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

Enabling **Launch automatically at system startup** in Settings registers the exact `java` / `javaw.exe` executable and the absolute path to `StayAwake-1.0.0-all.jar`.

| Operating System | Startup Registration |
| :--- | :--- |
| Windows | `HKCU\Software\Microsoft\Windows\CurrentVersion\Run` |
| macOS | `~/Library/LaunchAgents/com.stayawake.app.plist` |
| Linux | `~/.config/autostart/stayawake.desktop` or `$XDG_CONFIG_HOME/autostart/stayawake.desktop` |

**Important:** Keep `StayAwake-1.0.0-all.jar` in a permanent directory before enabling Auto-Start.

If you move or rename the JAR file later, toggle Auto-Start **off** and back **on** in Settings to update the startup entry.

### Quick Troubleshooting Checklist

| Symptom | Resolution |
| :--- | :--- |
| App exits immediately on launch without opening a tray icon | Another instance may already be running (`~/.stayawake/app.lock`), or your JRE may be a headless build without GUI support. Check `~/.stayawake/logs/stayawake.log`. |
| Global hotkeys do not trigger | **Windows:** Check antivirus exclusions. **macOS:** Enable both Accessibility and Input Monitoring for the host application or Java binary, then restart. **Linux:** Verify that your session uses X11. |
| System tray icon is invisible | **Windows:** Unhide `javaw.exe` in Taskbar system tray settings. **Linux (GNOME):** Install and enable `gnome-shell-extension-appindicator`, then log in again. |
| Auto-Start fails to register or fails on reboot | Ensure you are running the packaged `.jar` file and that its absolute path has not changed since enabling Auto-Start. |

---

## License & Third-Party Notices

- **Project License:** StayAwake is released into the public domain under [The Unlicense](LICENSE).
- **Third-Party Libraries:** This project bundles open-source libraries including FlatLaf, RxJava 3, JNA, JNativeHook, Jackson, SLF4J, and Logback. Full copyright notices and license details are listed in [THIRD-PARTY-LICENSES.txt](THIRD-PARTY-LICENSES.txt) and bundled inside `META-INF/THIRD-PARTY-LICENSES.txt` within the packaged JAR.
