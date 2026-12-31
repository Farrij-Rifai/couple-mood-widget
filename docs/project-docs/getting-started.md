# Panduan Mulai

## Description

Panduan orientasi untuk kontributor.

## Important

Implementasi Android MVP dan relay tersedia. Build debug menyediakan demo lokal tanpa Firebase. Pengiriman ke pasangan memerlukan konfigurasi Firebase dan relay HTTPS.

## Table of Contents

- [Scope](#scope)
- [Goals](#goals)
- [Non Goals](#non-goals)
- [Urutan kerja](#urutan-kerja)

## Scope

Orientasi dan urutan memulai pekerjaan.

## Goals

Membuat perubahan pertama dapat ditelusuri ke kebutuhan MVP.

## Non Goals

Mode demo tidak memverifikasi jaringan FCM atau kesiapan rilis.

## Urutan kerja

1. Baca [PRD](foundation/prd.md) dan [arsitektur](foundation/architecture.md).
2. Baca [status](foundation/status.md) untuk menemukan pekerjaan berikutnya.
3. Ikuti [README root](../../README.md) untuk build Android dengan JDK 17, SDK Platform 37.0 dan Build Tools 36.0.0. Jalankan uji domain, lint dan build debug melalui wrapper Gradle.
4. Jalankan `npm --prefix relay ci --ignore-scripts` lalu `npm --prefix relay test` dengan Node 24 untuk relay. Lihat [konfigurasi deployment](../../relay/README.md).
5. Gunakan [alur SDD](foundation/workflow.md) dan [matriks uji](development/testing.md) untuk perubahan berikutnya. [Prototipe LAN](development/pairing-prototype.md) adalah eksperimen terdahulu yang terpisah dari aplikasi aktif.
