# -*- coding: utf-8 -*-
"""用时 APK 构建脚本（不依赖 Gradle / Android Studio）。"""
import os
import shutil
import subprocess
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SDK = Path(os.environ.get("ANDROID_HOME")
           or os.environ.get("ANDROID_SDK_ROOT")
           or (Path.home() / "AppData" / "Local" / "Android" / "Sdk"))
BT = SDK / "build-tools" / "35.0.0"
ANDROID_JAR = SDK / "platforms" / "android-35" / "android.jar"
SRC = ROOT / "源码"
BUILD = ROOT / ".build"
OUT = ROOT / "发布"
APK = OUT / "用时_v1.1.0.apk"
KEYDIR = ROOT / "签名"
KEYSTORE = KEYDIR / "phonetime-debug.keystore"
VERSION_NAME = "1.1.0"
VERSION_CODE = "75"
STORE_PASS = os.environ.get("PHONETIME_STORE_PASS", "")
KEY_ALIAS = "androiddebugkey"
if not STORE_PASS:
    raise SystemExit("构建前请设置环境变量 PHONETIME_STORE_PASS（签名密钥库密码）")


def run(args):
    print(">>", " ".join(str(a) for a in args))
    subprocess.run([str(a) for a in args], check=True, cwd=str(SRC))


def find_tool(name, fallback_dir=None):
    p = shutil.which(name)
    if p:
        return p
    if fallback_dir:
        cand = Path(fallback_dir) / name
        if cand.exists():
            return str(cand)
    raise SystemExit("找不到工具: " + name)


def main():
    if BUILD.exists():
        shutil.rmtree(BUILD)
    for d in (BUILD / "gen", BUILD / "classes", BUILD / "dex", OUT, KEYDIR):
        d.mkdir(parents=True, exist_ok=True)

    java_home = os.environ.get("JAVA_HOME", "")
    keytool = find_tool("keytool", str(Path(java_home) / "bin") if java_home else None)
    if not KEYSTORE.exists():
        run([keytool, "-genkeypair", "-keystore", KEYSTORE,
             "-storepass", STORE_PASS, "-alias", KEY_ALIAS, "-keypass", STORE_PASS,
             "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000",
             "-dname", "CN=Android Debug,O=Android,C=US"])

    run([BT / "aapt2.exe", "compile", "--dir", "res", "-o", BUILD / "res.zip"])
    run([BT / "aapt2.exe", "link", "-o", BUILD / "base.apk",
         "-I", ANDROID_JAR, "--manifest", "AndroidManifest.xml",
         "-R", BUILD / "res.zip", "-A", "assets", "--java", BUILD / "gen",
         "--min-sdk-version", "26", "--target-sdk-version", "34",
         "--version-code", VERSION_CODE, "--version-name", VERSION_NAME,
         "--auto-add-overlay"])

    java_files = sorted(str(p) for p in (SRC / "src").rglob("*.java"))
    java_files.append(str(BUILD / "gen" / "com" / "kaelthr" / "phonetime" / "R.java"))
    javac = find_tool("javac", str(Path(java_home) / "bin") if java_home else None)
    run([javac, "-source", "8", "-target", "8", "-Xlint:-options", "-encoding", "UTF-8",
         "-bootclasspath", ANDROID_JAR, "-d", BUILD / "classes"] + java_files)

    jar = find_tool("jar", str(Path(java_home) / "bin") if java_home else None)
    run([jar, "cf", BUILD / "app.jar", "-C", BUILD / "classes", "."])
    run(["cmd.exe", "/c", str(BT / "d8.bat"), "--lib", str(ANDROID_JAR),
         "--min-api", "26", "--output", str(BUILD / "dex"), str(BUILD / "app.jar")])

    withdex = BUILD / "withdex.apk"
    shutil.copyfile(BUILD / "base.apk", withdex)
    with zipfile.ZipFile(withdex, "a", zipfile.ZIP_STORED) as z:
        z.write(BUILD / "dex" / "classes.dex", "classes.dex")

    run([BT / "zipalign.exe", "-f", "-p", "4", withdex, BUILD / "aligned.apk"])
    run(["cmd.exe", "/c", str(BT / "apksigner.bat"), "sign",
         "--ks", str(KEYSTORE), "--ks-pass", "pass:" + STORE_PASS,
         "--ks-key-alias", KEY_ALIAS, "--key-pass", "pass:" + STORE_PASS,
         "--out", str(APK), str(BUILD / "aligned.apk")])
    run(["cmd.exe", "/c", str(BT / "apksigner.bat"), "verify", "--verbose", str(APK)])

    print("APK:", APK, APK.stat().st_size, "bytes")


if __name__ == "__main__":
    main()
