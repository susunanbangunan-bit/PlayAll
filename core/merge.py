#!/usr/bin/env python3
"""
Menggabungkan PlayAll ke dalam source Winlator Ludashi supaya jadi 1 APK.

Pemakaian:  python3 core/merge.py <folder-repo-PlayAll> <folder-source-Winlator>

Yang dilakukan:
  1. Menyalin kode Kotlin PlayAll (+ jembatan WindowsCoreImpl) ke dalam app Winlator
  2. Menyalin aset (cheats.js, patch.js) dan resource (logo, tema)
  3. Menjadikan layar PlayAll sebagai layar pembuka aplikasi
  4. Mengganti ID aplikasi jadi com.playall.launcher (supaya tidak bentrok dengan Winlator asli)
  5. Memakai kunci tanda tangan PlayAll
"""
import re
import shutil
import sys
from pathlib import Path

PA = Path(sys.argv[1]).resolve()
CORE = Path(sys.argv[2]).resolve()
APP = CORE / "app"
MAIN = APP / "src" / "main"
PA_MAIN = PA / "app" / "src" / "main"
NEW_ID = "com.playall.launcher"
OLD_ID = "com.winlator.cmod"


def log(msg):
    print(f"[merge] {msg}", flush=True)


def must_replace(text, old, new, what, count=1):
    n = text.count(old)
    if n < 1:
        sys.exit(f"[merge] GAGAL: tidak menemukan {what}")
    return text.replace(old, new) if count == 0 else text.replace(old, new, count)


# 1. Kode Kotlin
dst = MAIN / "java" / "com" / "playall" / "launcher"
dst.mkdir(parents=True, exist_ok=True)
sources = list((PA_MAIN / "java" / "com" / "playall" / "launcher").glob("*.kt"))
sources.append(PA / "core" / "bridge" / "WindowsCoreImpl.kt")
for src in sources:
    code = src.read_text(encoding="utf-8")
    if re.search(r"\bR\.", code) and "import com.winlator.cmod.R" not in code:
        code = re.sub(r"^(package [^\n]+\n)", r"\1\nimport com.winlator.cmod.R\n", code, count=1)
    (dst / src.name).write_text(code, encoding="utf-8")
log(f"{len(sources)} file Kotlin disalin")

# 2. Aset & resource
for name in ("cheats.js", "patch.js"):
    target = MAIN / "assets" / name
    if target.exists():
        sys.exit(f"[merge] GAGAL: aset {name} sudah ada di Winlator")
    shutil.copy(PA_MAIN / "assets" / name, target)
shutil.copy(PA_MAIN / "res" / "drawable" / "playall_logo.xml", MAIN / "res" / "drawable" / "playall_logo.xml")

themes = (PA_MAIN / "res" / "values" / "themes.xml").read_text(encoding="utf-8")
# Winlator memakai Material Components 1.4 (belum ada Material3)
themes = themes.replace('parent="Theme.Material3.Dark.NoActionBar"', 'parent="Theme.MaterialComponents.NoActionBar"')
(MAIN / "res" / "values" / "playall_themes.xml").write_text(themes, encoding="utf-8")
log("aset & resource disalin")

# 3. Manifest
manifest_path = MAIN / "AndroidManifest.xml"
m = manifest_path.read_text(encoding="utf-8")
m = re.sub(r'\s*<category android:name="android.intent.category.LAUNCHER"\s*/>', "", m)
m = re.sub(r'android:label="[^"]*"', 'android:label="PlayAll"', m, count=1)
m = re.sub(r'(<application[^>]*?)android:icon="[^"]*"', r'\1android:icon="@drawable/playall_logo"', m, count=1, flags=re.S)
activities = """
        <!-- ===== PlayAll ===== -->
        <activity
            android:name="com.playall.launcher.MainActivity"
            android:exported="true"
            android:label="PlayAll"
            android:theme="@style/Theme.PlayAll">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
        <activity
            android:name="com.playall.launcher.FileBrowserActivity"
            android:exported="false"
            android:theme="@style/Theme.PlayAll" />
        <activity
            android:name="com.playall.launcher.GameActivity"
            android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboard|keyboardHidden|navigation|uiMode"
            android:exported="false"
            android:screenOrientation="sensorLandscape"
            android:theme="@style/Theme.PlayAll.Game" />
    </application>"""
m = must_replace(m, "</application>", activities, "</application>")
manifest_path.write_text(m, encoding="utf-8")
log("manifest diperbarui (PlayAll jadi layar pembuka)")

# 4. Authority provider: ganti supaya tidak bentrok dengan Winlator asli yang mungkin terpasang
changed = 0
for path in list(MAIN.rglob("*.java")) + list(MAIN.rglob("*.kt")) + list(MAIN.rglob("*.xml")):
    text = path.read_text(encoding="utf-8", errors="ignore")
    new = text.replace('"com.winlator.cmod.tileprovider"', f'"{NEW_ID}.tileprovider"')
    new = new.replace('"com.winlator.cmod.core.WinlatorFilesProvider"', f'"{NEW_ID}.core.WinlatorFilesProvider"')
    if new != text:
        path.write_text(new, encoding="utf-8")
        changed += 1
log(f"authority provider diganti di {changed} file")

# 5. build.gradle: ID aplikasi, versi, tanda tangan, dependency tambahan
gradle_path = APP / "build.gradle"
g = gradle_path.read_text(encoding="utf-8")
g = must_replace(g, f'applicationId "{OLD_ID}"', f'applicationId "{NEW_ID}"', "applicationId", count=0)
g = re.sub(r"versionCode \d+", "versionCode 1000", g)
g = re.sub(r'versionName "[^"]*"', 'versionName "1.0-playall"', g)
keystore = (PA / "keystore" / "debug.keystore").as_posix()
g = must_replace(g, "    signingConfigs {\n", f"""    signingConfigs {{
        playall {{
            storeFile file("{keystore}")
            storePassword "android"
            keyAlias "androiddebugkey"
            keyPassword "android"
        }}
""", "signingConfigs")
g = must_replace(g, "signingConfig signingConfigs.upstream", "signingConfig signingConfigs.playall", "release signingConfig")
g = must_replace(g, "    implementation 'androidx.appcompat:appcompat:1.7.0'\n",
                 "    implementation 'androidx.appcompat:appcompat:1.7.0'\n"
                 "    implementation 'androidx.webkit:webkit:1.8.0'\n"
                 "    implementation 'androidx.documentfile:documentfile:1.0.1'\n", "appcompat dependency")
gradle_path.write_text(g, encoding="utf-8")
log("build.gradle diperbarui")
log("SELESAI")
