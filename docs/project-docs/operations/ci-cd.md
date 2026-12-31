# CI dan CD

## Description

Gerbang kualitas build dan distribusi.

## Important

Workflow GitHub Actions tersedia di `.github/workflows/verify.yml`. Workspace belum berupa repositori Git, sehingga workflow belum dijalankan di GitHub. Relay sudah dideploy manual ke Cloudflare Workers; distribusi aplikasi produksi belum aktif.

## Table of Contents

- [Scope](#scope)
- [Goals](#goals)
- [Non Goals](#non-goals)
- [Gerbang yang tersedia](#gerbang-yang-tersedia)

## Scope

Pemeriksaan dokumentasi, aplikasi Android, dan relay.

## Goals

Build dan rilis dapat diulang untuk Android dan relay.

## Non Goals

Belum mengaktifkan deployment otomatis atau menjalankan uji instrumentasi dalam workflow.

## Gerbang yang tersedia

- Periksa tautan dokumentasi dan cakupan ID kebutuhan dalam matriks pengujian.
- Job Android memakai JDK 17, SDK Platform 37.0 dan Build Tools 36.0.0. Jalankan lint, uji domain, build APK debug dan kompilasi APK uji instrumentasi. APK debug diunggah sebagai artefak.
- Job relay memakai Node 24, instalasi lockfile melalui `npm ci --ignore-scripts`, kompilasi TypeScript, 6 uji Node dan 13 uji Worker tanpa Firebase nyata. Dry run Wrangler memverifikasi bundle Worker tanpa deployment atau token akun Cloudflare.
- Sebelum promosi rilis, verifikasi pairing tiga klien simulasi, privasi sesi, widget, dan iklan uji. Simpan kredensial di pengelola rahasia, terpisah dari build aplikasi.
- Build rilis memerlukan `app/google-services.json`, `-PrelayUrl=https://...` serta empat secret lingkungan `COUPLE_SIGNING_*` yang dijelaskan di [README](../../../README.md). Workflow verifikasi tidak memakai kredensial produksi.
