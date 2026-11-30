# StayAwake

A lightweight, cross-platform system tray utility for **Windows**, **macOS**, and **Linux** that prevents your display and system from entering sleep mode.  
Distributed as a standalone executable fat JAR (`StayAwake-1.0.0-all.jar`), it supports countdown timers, process-exit monitoring, battery threshold protection, global hotkeys, and OS auto-start.

---

## Requirements & Running the JAR

### 1. Java Runtime
- Requires **Java 21 or later** with desktop GUI (`java.desktop` / AWT / Swing) support.
  > **Note:** Headless JRE builds (such as `openjdk-21-jre-headless` on Linux) do not include `SystemTray` support and cannot run StayAwake.
- Verify your Java version:
  ```bash
  java -version
  ```

### 2. Launching the Application
- **Standard launch (macOS / Linux / Windows):**
  ```bash
  java -jar StayAwake-1.0.0-all.jar
  ```
- **Windows background launch (without keeping a terminal window open):**
  ```powershell
  javaw -jar StayAwake-1.0.0-all.jar
  ```
  *(Double-clicking `StayAwake-1.0.0-all.jar` in Windows File Explorer also uses `javaw.exe` if `.jar` files are associated with Java.)*

### 3. Building the JAR from Source (Optional)
```bash
./gradlew clean shadowJar
```
The runnable fat JAR is generated at `build/libs/StayAwake-1.0.0-all.jar`.

### 4. Data, Logs & Single-Instance Lock
- **Configuration & Logs Directory:** `~/.stayawake/` (Windows: `%USERPROFILE%\.stayawake\`)
  - `config.json` — Saved user preferences (theme, language, hotkey, timer, battery rules)
  - `logs/stayawake.log` — Rolling application logs
  - `app.lock` — OS-level file lock preventing multiple instances from running simultaneously

---

## Windows Setup & Notes

### 1. Windows Defender / Antivirus False Positives
StayAwake bundles `JNativeHook` to listen for global hotkeys. Because `JNativeHook` extracts and loads a native DLL to capture global keystrokes, Windows Defender or third-party antivirus software may occasionally flag it as a keylogger and block the hotkey listener.

1. Open **Windows Security** → **Virus & threat protection** → **Manage settings**.
2. Under **Exclusions**, click **Add or remove exclusions** and add the folder containing `StayAwake-1.0.0-all.jar`.

### 2. Always Showing the System Tray Icon
Because the app runs inside the Java runtime, Windows groups its tray icon under the Java executable (`javaw.exe` / `Java(TM) Platform SE binary`).
- If the icon is hidden in the taskbar overflow menu (`^`), drag it directly onto the taskbar, or open **Settings → Personalization → Taskbar → Other system tray icons** and switch **Java(TM) Platform SE binary** (`javaw.exe`) to **On**.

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
StayAwake sets `apple.awt.UIElement=true` at startup so it runs cleanly as a menu bar utility without cluttering the Dock.

### 2. Required Permissions for Global Hotkeys (Mandatory)
macOS blocks global keyboard listeners unless explicit privacy permissions are granted to the process running the JAR.

1. Open **System Settings** → **Privacy & Security**.
2. Enable the host executable under **both** of the following sections:
   - **Accessibility**
   - **Input Monitoring**
3. **Which executable to authorize:**
   - **When running via Terminal:** Authorize your terminal app (`Terminal.app`, `iTerm.app`, etc.).
   - **When using Auto-Start (`LaunchAgents`):** macOS `launchd` invokes the `java` binary directly (`$JAVA_HOME/bin/java`). Add that `java` binary to both **Accessibility** and **Input Monitoring** if you use global hotkeys after logging in.
4. **Restart StayAwake completely** after changing permissions for them to take effect.

### 3. Removing the Quarantine Attribute on Downloaded JARs
If you downloaded `StayAwake-1.0.0-all.jar` from a browser, macOS Gatekeeper may block `JNativeHook` from loading its extracted native `.dylib`. Clear the quarantine attribute before running:
```bash
xattr -d com.apple.quarantine StayAwake-1.0.0-all.jar
```

### 4. Verifying Sleep Prevention
Run the following command in Terminal while StayAwake is active:
```bash
pmset -g assertions
```
- Confirm active assertions appear for `PreventUserIdleDisplaySleep` and `PreventUserIdleSystemSleep`.

---

## Linux Setup & Notes

### 1. X11 vs. Wayland Session Limitations
| Feature | X11 | Wayland (Default on Modern Ubuntu/Fedora) |
| :--- | :---: | :---: |
| Sleep Prevention (`systemd-inhibit`) | Supported | Supported |
| System Tray Icon | Supported | Extension required (GNOME) |
| Global Hotkeys (`JNativeHook`) | Supported | **Not Supported** (global key capture blocked by Wayland) |
| AWT Robot Fallback | Supported | **Not Supported** |

- **Wayland Users:** Sleep prevention and tray menu controls work normally, but if you require global hotkeys, select an **X11 (Xorg)** session at your display manager login screen.
- Check your current session type:
  ```bash
  echo $XDG_SESSION_TYPE
  ```

### 2. Enabling System Tray Icons on GNOME
Modern GNOME desktops (such as Ubuntu) hide AppIndicator tray icons by default. Install the AppIndicator extension if the tray icon does not appear:

- **Ubuntu / Debian:**
  ```bash
  sudo apt update
  sudo apt install openjdk-21-jre gnome-shell-extension-appindicator
  ```
- **Fedora:**
  ```bash
  sudo dnf install java-21-openjdk gnome-shell-extension-appindicator
  ```
- After installing the extension, **log out and log back in**, then enable **AppIndicator and KStatusNotifierItem Support** in the **Extensions** app.

### 3. Verifying Sleep Prevention
```bash
systemd-inhibit --list
```
- Confirm `StayAwake` is listed under the `WHO` column.
- StayAwake binds the inhibitor lifetime to an open pipe; even if the JVM terminates abruptly (`kill -9`), the kernel closes the pipe and `systemd` immediately releases the sleep lock.

---

## General Features & Troubleshooting (FAQ)

### Battery Safeguard & Warning Override
- When running unplugged on battery power and the charge drops to or below your configured threshold, StayAwake automatically disables sleep prevention (or blocks activation if strict blocking is enabled).
- If you explicitly confirm the low-battery warning dialog to **keep awake anyway**, StayAwake remembers your override and keeps sleep prevention active until you plug in AC power or turn StayAwake off.

### Auto-Start Path Requirements
- Enabling **Launch automatically at system startup** in Settings registers the exact `java` / `javaw.exe` executable and the absolute path to `StayAwake-1.0.0-all.jar`:
  - **Windows:** `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`
  - **macOS:** `~/Library/LaunchAgents/com.stayawake.app.plist`
  - **Linux:** `~/.config/autostart/stayawake.desktop` (or `$XDG_CONFIG_HOME/autostart/stayawake.desktop`) - **Important:** Keep `StayAwake-1.0.0-all.jar` in a permanent directory before enabling Auto-Start. If you move or rename the JAR file later, toggle Auto-Start **off** and back **on** in Settings to update the startup entry.  ### Quick Troubleshooting Checklist \vert{} Symptom \vert{} Resolution \vert{} \vert{} :--- \vert{} :--- \vert{} \vert{} App exits immediately on launch without opening a tray icon \vert{} Another instance is already running (`~/.stayawake/app.lock`), or your JRE is a headless build without GUI support. Check `~/.stayawake/logs/stayawake.log`. \vert{} \vert{} Global hotkeys do not trigger \vert{} **Windows:** Whitelist the JAR directory in antivirus settings. **macOS:** Enable both *Accessibility* and *Input Monitoring* for your terminal or `java` binary and restart. **Linux:** Verify `echo $XDG_SESSION_TYPE` outputs `x11`. |
| System tray icon is invisible | **Windows:** Unhide `javaw.exe` in Taskbar system tray settings. **Linux (GNOME):** Install and enable `gnome-shell-extension-appindicator` and re-login. |
| Auto-Start fails to register or fails on reboot | Ensure you are running from the packaged `.jar` file (not unpacked IDE `.class` files) and that the `.jar` path has not been moved since enabling Auto-Start. |

---

## License & Third-Party Notices

- **Project License:** StayAwake is released into the public domain under [The Unlicense](LICENSE).
- **Third-Party Libraries:** This project bundles open-source libraries including FlatLaf, RxJava 3, JNA, JNativeHook, Jackson, SLF4J, and Logback. Full copyright notices and license details are listed in [THIRD-PARTY-LICENSES.txt](THIRD-PARTY-LICENSES.txt) (and bundled inside `META-INF/THIRD-PARTY-LICENSES.txt` within the packaged JAR).