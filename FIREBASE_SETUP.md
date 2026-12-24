# Panduan Konfigurasi Firebase — Transaction Flow

## Status integrasi (sudah selesai)

- `app/google-services.json` dari proyek Firebase **transaction-flow-381d1**
  sudah diletakkan di folder `app/`.
- Plugin Gradle **google-services 4.6.0** aktif dan terverifikasi: resource
  `google_api_key` & `google_app_id` sudah benar-benar diinjeksi ke APK.
- `applicationId` = **`com.fantrative.transaction.flow`** — sudah disamakan
  dengan `package_name` pada konfigurasi Firebase (namespace Kotlin tetap
  `com.fantrative.transactionflow`; keduanya sengaja dipisah).
- Build `compileDebugKotlin`, `assembleDebug`, dan 46 unit test semuanya lolos
  dengan konfigurasi ini.

## Yang masih perlu Anda lakukan di konsol Firebase

### 1. Aktifkan Authentication

Firebase Console → **Authentication → Get started → Sign-in method**:

1. **Email/Password** → Enable → Save.
2. **Google** → Enable → pilih project support email → Save.

### 2. Tambahkan SHA-1 agar Login Google aktif

`google-services.json` saat ini memiliki `oauth_client: []`, sehingga tombol
"Masuk dengan Google" di aplikasi masih menampilkan pesan "belum
dikonfigurasi" (desain aman: tidak crash). Untuk mengaktifkannya:

```bash
cd app && keytool -list -v -keystore ~/.android/debug.keystore \
  -alias androiddebugkey -storepass android -keypass android | grep SHA1
```

1. Tempel SHA-1 di **Project settings → Your apps → (aplikasi Android)
   com.fantrative.transaction.flow → Add fingerprint**.
2. **Download ulang `google-services.json`** dan timpa `app/google-services.json`
   (berkas baru akan memuat `oauth_client` + `default_web_client_id`).
3. Build ulang: `./gradlew assembleDebug`.
4. Aktifkan juga penyedia **Google** di Authentication (langkah 1).

> Login Google hanya berfungsi di perangkat/emulator dengan Google Play
> Services. Login email sudah berfungsi tanpa SHA-1.

### 3. Buat Cloud Firestore

1. **Build → Firestore Database → Create database**.
2. Pilih lokasi (mis. `asia-southeast2` untuk Jakarta).
3. Mulai dalam mode production (rules sudah disediakan — langkah 4).

### 4. Terapkan Security Rules

Salin seluruh isi **`firestore.rules`** (di akar proyek) ke
**Firestore → Rules → Edit rules → Publish**.

Inti aturan: hanya pemilik UID yang dapat membaca/mengubah data di
`users/{uid}/...`, jumlah/nominal divalidasi tipe dan rentangnya, audit log
bersifat tambah-saja.

### 5. Terapkan Composite Indexes

**Cara cepat (butuh Firebase CLI):**

```bash
npm install -g firebase-tools
firebase login
firebase deploy --only firestore:indexes
```
(`firebase.json` sudah disediakan di akar proyek untuk ini.)

**Cara manual:** saat membuka Riwayat Transaksi dengan filter, Firestore akan
mencatat error "query requires an index" di Logcat beserta tautan — klik tautan
tersebut di konsol untuk membuat index otomatis. Index yang dibutuhkan juga
tercantum di `firestore.indexes.json`:
- `transactions`: (dateIso DESC, createdAt DESC)
- `transactions`: (type, dateIso DESC, createdAt DESC)
- `transactions`: (accountId, dateIso DESC, createdAt DESC)
- `transactions`: (categoryId, dateIso DESC, createdAt DESC)
- `transactions`: (transferId, direction)

### 6. Verifikasi

1. Jalankan aplikasi → login dengan email → daftar akun baru.
2. Pastikan di Firestore muncul `users/{uid}` berisi `accounts` (Saldo & Cash)
   dan `categories` (kategori bawaan).
3. Coba login Google di perangkat fisik (setelah SHA-1 ditambahkan).

## Catatan penting

- **Jangan pernah commit `google-services.json` ke repositori publik**
  (`.gitignore` sudah mengecualikannya; berkas di folder app/ bersifat lokal).
- Versi Firebase BoM sengaja dikunci ke **33.7.0**, bukan 35.x: artefak
  Firebase 35.x dikompilasi dengan metadata Kotlin 2.4 yang tidak terbaca
  oleh Kotlin 2.1.0 pada proyek ini (terverifikasi saat kompilasi).
- Bila menambah SHA-1 rilis, tambahkan juga fingerprint keystore produksi
  di Project settings sebelum membuat signed APK.
- Ketika suatu saat Kotlin proyek di-upgrade ke ≥ 2.2, BoM boleh dinaikkan
  ke 35.x tanpa perubahan kode lainnya.
