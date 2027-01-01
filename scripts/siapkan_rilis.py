#!/usr/bin/env python3
"""Build one signed release APK; keep signing secrets private and outside Git."""
import argparse
import os
from pathlib import Path
import re
import secrets
import subprocess
import sys

ROOT = Path(__file__).resolve().parent.parent
NAMES = ("COUPLE_SIGNING_STORE_FILE", "COUPLE_SIGNING_STORE_PASSWORD", "COUPLE_SIGNING_KEY_ALIAS", "COUPLE_SIGNING_KEY_PASSWORD")


def read_properties(path):
    if not path.is_file():
        return {}
    result = {}
    for line in path.read_text().splitlines():
        if line.strip() and not line.lstrip().startswith(("#", "!")) and "=" in line:
            key, value = line.split("=", 1)
            result[key.strip()] = re.sub(r"\\([\\:= ])", r"\1", value.strip())
    return result


def certificate(values):
    env = dict(os.environ, **values)
    result = subprocess.run([
        "keytool", "-J-Duser.language=en", "-list", "-v", "-keystore", values[NAMES[0]],
        "-storepass:env", "COUPLE_SIGNING_STORE_PASSWORD", "-alias", values[NAMES[2]],
    ], env=env, text=True, capture_output=True)
    if result.returncode:
        raise RuntimeError("Keystore/password/alias tidak valid. Kunci yang ada tidak diubah.")
    if "Android Debug" in result.stdout or values[NAMES[2]].lower() == "androiddebugkey":
        raise RuntimeError("Kunci Android debug tidak boleh dipakai sebagai signing release.")
    fingerprint = re.search(r"SHA256:\s*([0-9A-F:]+)", result.stdout)
    if not fingerprint:
        raise RuntimeError("Fingerprint sertifikat tidak terbaca. Pastikan keytool memakai locale Inggris.")
    return fingerprint.group(1)


def prepare_signing(config_dir):
    config = config_dir / "keystore.properties"
    external = Path.home() / ".config/couple-mood/signing.properties"
    chosen = external if external.is_file() else config
    values = read_properties(chosen)
    values.update({k: os.environ[k] for k in NAMES if os.environ.get(k)})
    if chosen.exists() and not values:
        raise RuntimeError("Konfigurasi signing kosong. Pulihkan konfigurasi; script tidak membuat kunci pengganti.")
    if values:
        if not all(values.get(k) for k in NAMES):
            raise RuntimeError("Konfigurasi signing belum lengkap. Lengkapi COUPLE_SIGNING_*; kunci lama tidak diganti.")
        key = Path(values[NAMES[0]])
        if not key.is_absolute():
            key = ROOT / key
        if not key.is_file():
            raise RuntimeError("Keystore lama tidak ditemukan. Pulihkan dari cadangan; script tidak menggantinya.")
        values[NAMES[0]] = str(key)
        return values
    # Refuse to silently replace an orphaned release keystore in a customary location.
    candidates = [key for directory in (ROOT, ROOT / "app")
                  for pattern in ("*.jks", "*.keystore", "*.p12", "*.pfx")
                  for key in directory.glob(pattern)]
    config_dir.mkdir(parents=True, exist_ok=True, mode=0o700)
    config_dir.chmod(0o700)
    key = config_dir / "couple-mood-release.p12"
    if key.exists() or candidates:
        raise RuntimeError("Keystore sudah ada tanpa konfigurasi. Pulihkan/isi keystore.properties; kunci tidak ditimpa.")
    password = secrets.token_urlsafe(32)
    values = dict(zip(NAMES, (str(key), password, "couplemood", password)))
    env = dict(os.environ, COUPLE_KEYTOOL_PASSWORD=password)
    result = subprocess.run([
        "keytool", "-genkeypair", "-keystore", str(key), "-storetype", "PKCS12",
        "-storepass:env", "COUPLE_KEYTOOL_PASSWORD", "-keypass:env", "COUPLE_KEYTOOL_PASSWORD",
        "-alias", "couplemood", "-keyalg", "RSA", "-keysize", "3072", "-validity", "10000",
        "-dname", "CN=Couple Mood", "-noprompt", "-J-Duser.language=en",
    ], env=env, capture_output=True, text=True)
    if result.returncode:
        raise RuntimeError("Pembuatan keystore gagal. Pastikan JDK/keytool tersedia; password tidak dicetak.")
    key.chmod(0o600)
    content = "# Private signing configuration. Back up this folder securely.\n"
    content += "".join(k + "=" + v.replace("\\", "\\\\").replace(":", "\\:") + "\n" for k, v in values.items())
    fd = os.open(config, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(fd, "w") as output:
        output.write(content)
    return values


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--prepare-only", action="store_true", help="Prepare signing and print the public fingerprint, without building")
    parser.add_argument("--production-ads", action="store_true", help="Use production ad IDs instead of test ads")
    args = parser.parse_args()
    if not (ROOT / "app/google-services.json").is_file():
        raise RuntimeError("app/google-services.json belum tersedia untuk id.couplemood.")
    values = prepare_signing(ROOT / ".local-signing")
    sha256 = certificate(values)
    print("SHA-256 sertifikat release (publik, bukan token debug):", sha256, flush=True)
    if args.prepare_only:
        return
    env = dict(os.environ, **values)
    subprocess.run([
        str(ROOT / "gradlew"), "--no-daemon", "--console=plain", "-g", str(ROOT / ".prototype-tools/cache"),
        ":app:assembleRelease", ":app:lintRelease", ":app:testDebugUnitTest",
        "-PtestAds=" + ("false" if args.production_ads else "true"),
    ], cwd=ROOT, env=env, check=True)
    print("\nAPK tunggal untuk dibagikan:", ROOT / "app/build/outputs/apk/release/app-release.apk")
    print("App Check: Play Integrity. Debug provider tidak disertakan pada release.")
    print("Iklan:", "produksi" if args.production_ads else "unit uji, aman untuk testing dua HP")
    print("Cadangkan keystore dan properties secara pribadi; keduanya tidak masuk Git.")


if __name__ == "__main__":
    try:
        main()
    except (RuntimeError, subprocess.CalledProcessError) as error:
        print("Persiapan rilis gagal:", error, file=sys.stderr)
        sys.exit(1)
