# Transaction Flow

Aplikasi Android native pengelolaan keuangan pribadi — modern, profesional,
aman, responsif, dengan sistem pencatatan transaksi lengkap.

- **Package (applicationId)**: `com.fantrative.transaction.flow` (terdaftar di konsol Firebase; namespace Kotlin tetap `com.fantrative.transactionflow`)
- **Bahasa**: Kotlin (Jetpack Compose + Material 3)
- **Database utama**: Firebase Cloud Firestore (cache offline persisten bawaan)
- **Autentikasi**: Firebase Authentication (Google Sign-In via Credential Manager + Email/Password)
- **Arsitektur**: MVVM + Clean Architecture proporsional + Repository Pattern + Hilt
- **minSdk 24 / targetSdk 35** (lihat "Jalur Upgrade" bila ingin naik ke SDK 36+)

## Ringkasan fitur

| Fitur | Status |
| --- | --- |
| Login Google + Email/Password (registrasi, verifikasi email, lupa/reset password) | ✅ |
| 24 halaman: Splash, Onboarding, Login, Register, Lupa Password, Verifikasi Email, Beranda, Tambah/Edit Transaksi, Detail Transaksi, Riwayat (+filter & pencarian), Laporan, Kalender, Manajemen Akun, Anggaran, Target Tabungan, Utang & Piutang, Tagihan, Langganan, Transfer, Backup/Restore, Keamanan, Pengaturan Notifikasi, Pengaturan Aplikasi, Profil | ✅ |
| Navigasi bawah 5 bagian: Beranda • Laporan • TAMBAH • Riwayat • Lainnya | ✅ |
| Dua akun default (Saldo & Cash, saldo awal Rp0) + akun kustom | ✅ |
| Transfer antar akun = DUA entri terhubung atomik (tidak dihitung pemasukan/pengeluaran) | ✅ |
| Mesin saldo berbasis ledger (diaudit lewat unit test, tanpa penghitungan ganda) | ✅ |
| 12 jenis notifikasi lokal (termasuk pengingat 21.00 dengan teks wajib) | ✅ |
| Anggaran harian/mingguan/bulanan + per kategori, peringatan 75/90/100% | ✅ |
| Backup terenkripsi AES-256-GCM + checksum SHA-256 + restore gabung/ganti | ✅ |
| Keamanan: PIN, biometrik, auto-lock, FLAG_SECURE, audit log 26 event | ✅ |
| OCR struk (ML Kit) & input suara (SpeechRecognizer) — selalu dengan konfirmasi | ✅ |
| Deteksi duplikat, smart rules, split pengeluaran, reimbursement, transaksi berulang, analisis kebiasaan, rekomendasi anggaran, net worth | ✅ |
| Ekspor PDF / Excel (.xlsx) / CSV | ✅ |
| Firestore Security Rules ketat + composite indexes | ✅ |

## Cara membuka proyek

1. Buka folder ini di **Android Studio** (Hedgehog atau lebih baru).
2. Konfigurasi Firebase **sudah terintegrasi**: `app/google-services.json` dari
   proyek `transaction-flow-381d1` sudah ada dan plugin google-services 4.6.0
   aktif. Langkah yang tersisa (aktifkan Authentication, buat Firestore,
   SHA-1 untuk Login Google, rules & index) ada di **FIREBASE_SETUP.md**.
3. Build:
   ```bash
   ./gradlew assembleDebug        # APK debug
   ./gradlew testDebugUnitTest    # 71 unit test
   ./gradlew connectedDebugAndroidTest  # UI test (butuh emulator/perangkat)
   ```

## Authentication Center

Lima metode autentikasi nyata berbasis Firebase:

| Metode | Implementasi | Status tombol |
| --- | --- | --- |
| Email & Kata Sandi | Firebase Auth + verifikasi email + reset | Selalu (provider aktif) |
| Nomor Telepon (OTP) | Firebase Phone Auth (E.164, 6 kotak OTP, hitung mundur kirim ulang, pembatas percobaan) | Selalu (provider aktif) |
| Google | Credential Manager (Google Identity Services) + ID token | Hanya bila `default_web_client_id` ada di google-services.json (setelah SHA-1 ditambahkan) |
| Apple | OAuth `apple.com` resmi Firebase | **Tersembunyi** sampai `AuthProviders.APPLE_AUTH_ENABLED = true` + konfigurasi Apple Developer (tidak ada tombol palsu) |
| Tamu | Firebase Anonymous Auth + popup konfirmasi + banner MODE TAMU | Selalu (provider aktif) |

Fitur pengelolaan akun: **account linking** (upgrade tamu → permanen dengan
UID dan data yang sama), pusat autentikasi di Profil/Lainnya (status provider,
connect/unlink dengan proteksi metode terakhir, ubah kata sandi dengan
reauth, hapus akun dengan penghapusan data Firestore), konflik kredensial
ditangani tanpa penggabungan otomatis. Ketersediaan provider dikendalikan
`domain/auth/AuthProviders.kt` (kelola developer, bukan asumsi SDK).

Desain auth: monokrom fintech (hitam/putih/abu-abu), light & dark mengikuti
pengaturan tema aplikasi, animasi halus yang menghormati preferensi
reduced-motion, dan seluruh komponen reusable di `ui/screens/auth/AuthComponents.kt`.

## Struktur kode

```
app/src/main/java/com/fantrative/transactionflow/
├── core/            util murni (Rupiah, tanggal, validasi, AppResult)
├── domain/
│   ├── model/       model data (Account, Transaction, Budget, ...)
│   ├── engine/      logika murni (BalanceEngine, BudgetEvaluator,
│   │                 ReminderGate, DuplicateDetector, ReportAggregator, ...)
│   └── repository/  kontrak repository (antarmuka)
├── data/
│   ├── firebase/    FirebaseProvider, FirestorePaths, FirestoreMappers
│   ├── repository/  implementasi repository (batch atomik, pagination)
│   ├── backup/      kodek + manajer backup terenkripsi
│   ├── export/      CSV / XLSX ringan / PDF
│   ├── notifications/ channel, helper, deep link, aksi notifikasi
│   ├── settings/    (DataStore berada di SettingsRepositoryImpl)
│   └── work/        10 worker + scheduler + boot/alarm receiver
├── security/        PIN, biometrik, app lock, kripto
├── ocr/ voice/      OCR struk & input suara (draf + konfirmasi)
├── navigation/     Routes, MainScaffold (bottom nav), AppNavHost
└── ui/
    ├── theme/ components/ charts/   design system + wrapper MPAndroidChart
    └── screens/     24 layar per domain fitur
```

## Keputusan teknis penting

1. **Sumber kebenaran saldo = ledger transaksi.** `Account.balanceCurrent`
   hanyalah cache tampilan yang diperbarui atomik bersama transaksi
   (`FieldValue.increment`). Saldo dapat dihitung ulang kapan pun dengan
   `BalanceEngine` — diuji unit test.
2. **Transfer = dua entri** (OUT + IN) dengan `transferId` sama, ditulis dalam
   satu `WriteBatch` bersama pembaruan saldo kedua akun dan metadata transfer.
   `BalanceEngine.incomeExpenseTotals()` mengeluarkan transfer sehingga tidak
   pernah terhitung ganda.
3. **Tanpa Room.** Firestore sudah memiliki cache offline persisten + antrean
   tulis otomatis. Menambah Room justru menciptakan dua sumber data yang saling
   bertentangan (dilarang spesifikasi). DataStore dipakai untuk preferensi.
4. **Transaksi terjadwal ≠ transaksi aktual.** Transaksi berulang hanya
   menjadi transaksi nyata setelah pengguna menekan "Catat Sekarang"
   (`realizeRecurring`). Target tabungan murni data perencanaan.
5. **Notifikasi anti-ganda**: ID stabil per (jenis, objek, periode) +
   `setOnlyAlertOnce` + nama unik WorkManager + alarm tepat waktu 21.00
   (fallback otomatis bila izin `SCHEDULE_EXACT_ALARM` dicabuk).
6. **google-services.json tidak pernah dipalsukan.** Plugin diterapkan
   kondisional; tanpa file, aplikasi menampilkan petunjuk konfigurasi.
7. **PIN di-hash PBKDF2 (120.000 iterasi)** — tidak pernah plaintext, tidak
   pernah disinkronkan ke cloud. Pengaturan dicerminkan ke Firestore kecuali
   keamanan perangkat.

## Jalur upgrade (bila ingin versi terbaru)

Stack sengaja dikunci ke kombinasi yang teruji (AGP 8.9.1 + Gradle 8.11.1 +
Kotlin 2.1.0 + KSP 2.1.0-1.0.29 + Compose BOM 2024.12.01 + Firebase BoM 33.7.0
+ Hilt 2.57.2). Semua versi ada di `gradle/libs.versions.toml` — naikkan
bertahap (Kotlin → KSP → AGP/Gradle → Compose BOM → Firebase BoM) lalu
jalankan ulang `./gradlew assembleDebug testDebugUnitTest`. Pada Desember 2026
versi stabil terbaru sudah jauh lebih tinggi (AGP 9.5 / Kotlin 2.5 / Firebase
BoM 35.3); kombinasi dikunci agar build pertama Anda dijamin hijau — kode
tidak memakai API apa pun yang lebih baru dari SDK 35.

## Pengujian yang sudah dijalankan (lingkungan build nyata)

- `./gradlew :app:compileDebugKotlin` → **0 error**
- `./gradlew :app:assembleDebug` → **APK debug berhasil** (±70 MB, ML Kit multi-ABI)
- `./gradlew :app:testDebugUnitTest` → **46/46 test lulus**
  (mesin saldo, transfer tanpa penghitungan ganda, anggaran 75/90/100%,
  gerbang pengingat 21.00, deteksi duplikat, agregasi laporan, kalkulator
  utang/cicilan, parser suara, validasi input, integritas backup)
- `./gradlew :app:assembleDebugAndroidTest` → **UI test terkompilasi**
  (LoginScreenTest, MainNavigationTest, DesignSystemTest — jalankan di
  emulator dengan `connectedDebugAndroidTest`)

Yang BELUM dijalankan di sini (butuh emulator + akun Firebase asli):
uji instrumentasi berjalan, uji Security Rules via emulator Firestore,
dan alur end-to-end login Google. Lihat TESTING.md.

## Keamanan data

- Firestore Security Rules (`firestore.rules`) memaksa isolasi per UID dan
  validasi tipe/nilai; audit log bersifat append-only.
- Password TIDAK PERNAH disimpan di Firestore (Firebase Auth menanganinya).
- Backup file dienkripsi AES-256-GCM dengan kunci turunan passphrase
  (PBKDF2) + checksum SHA-256 untuk integritas.
- FLAG_SECURE aktif saat PIN/biometrik menyala (isi layar tersembunyi di
  recent apps).
