#!/bin/zsh
set -euo pipefail

# Satu APK Play Integrity untuk pengujian antar-HP; tidak membuat salinan APK.
repo_dir="${0:A:h:h}"
cd "$repo_dir"
apk="$repo_dir/app/build/outputs/apk/release/app-release.apk"

if [[ ! -f "$apk" ]]; then
  print -u2 'APK testing belum tersedia. Jalankan dari root repository:'
  print -u2 './scripts/siapkan-rilis.command'
  exit 1
fi

sdk_dir=""
if [[ -f local.properties ]]; then
  sdk_dir="$(sed -n 's/^sdk.dir=//p' local.properties)"
fi
adb_path="$sdk_dir/platform-tools/adb"
if [[ ! -x "$adb_path" ]]; then
  adb_path="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}/platform-tools/adb"
fi
if [[ ! -x "$adb_path" ]]; then
  adb_path="$(command -v adb || true)"
fi
if [[ ! -x "$adb_path" ]]; then
  print -u2 'ADB belum ditemukan. Periksa SDK Platform-Tools dan sdk.dir di local.properties.'
  exit 1
fi

if (( $# > 1 )); then
  print -u2 'Pemakaian: ./scripts/pasang-testing.command [SERIAL_HP]'
  exit 1
fi

device_output="$("$adb_path" devices)"
device_ids=("${(@f)$(print -r -- "$device_output" | awk 'NR > 1 && $2 == "device" {print $1}')}" )
device_ids=("${(@)device_ids:#}")
if (( ${#device_ids} == 0 )); then
  print -u2 'Tidak ada perangkat siap. Sambungkan HP, buka kunci layar dan izinkan USB debugging.'
  print -r -- "$device_output"
  exit 1
fi

device_id="${1:-}"
if [[ -z "$device_id" ]]; then
  if (( ${#device_ids} == 1 )); then
    device_id="$device_ids[1]"
  else
    print -r -- "$device_output"
    read 'device_id?Masukkan serial HP yang ingin diperbarui: '
  fi
fi

if (( ${device_ids[(Ie)$device_id]} == 0 )); then
  print -u2 'Serial yang dipilih tidak ditemukan sebagai perangkat siap. Periksa adb devices.'
  exit 1
fi

print -r -- "APK resmi: $apk"
print -r -- "Perangkat: $device_id"
"$adb_path" -s "$device_id" install -r "$apk"
print 'Selesai. Buka Couple Mood (id.couplemood). Tidak perlu memasukkan token debug App Check.'
print 'Aplikasi Couple Mood Demo lama tidak dicopot otomatis; datanya tidak disentuh.'
