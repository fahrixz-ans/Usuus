# Panduan Konfigurasi Firebase — Transaction Flow

Aplikasi ini TIDAK menyertakan `google-services.json` karena berkas tersebut
berisi identifier proyek Anda dan harus dibuat dari konsol Firebase Anda
sendiri. Tanpa berkas itu proyek tetap bisa dikompilasi — aplikasi menampilkan
halaman petunjuk, bukan crash. Setelah berkas tersedia, seluruh fitur
aktif otomatis.

## Langkah 1 — Buat proyek Firebase

1. Buka https://console.firebase.google.com → **Add project**.
2. Beri nama (mis. "Transaction Flow") → lanjutkan (Google Analytics opsional).

## Langkah 2 — Daftarkan aplikasi Android

1. **Project settings → Your apps → Android icon**.
2. Android package name: **`com.fantrative.transactionflow`**
   (harus persis — tidak boleh berbeda).
3. (Opsional) SHA-1 untuk Google Sign-In:
   ```bash
   cd app && keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android | grep SHA1
   ```
   Tempel nilai SHA-1 di form. **Tanpa SHA-1, login Google akan gagal.**
4. Klik **Register app** → **Download `google-services.json`**.
5. Letakkan berkas di **`app/google-services.json`** (di dalam folder app/).
6. Build ulang: `./gradlew assembleDebug`.

## Langkah 3 — Aktifkan Authentication

Firebase Console → **Authentication → Get started → Sign-in method**:

1. **Email/Password** → Enable → Save.
2. **Google** → Enable → pilih project support email → Save.

## Langkah 4 — Buat Cloud Firestore

1. **Build → Firestore Database → Create database**.
2. Pilih lokasi (mis. `asia-southeast2` untuk Jakarta).
3. Mulai dalam mode production (rules sudah disediakan — langkah 5).

## Langkah 5 — Terapkan Security Rules

Salin seluruh isi **`firestore.rules`** (di akar proyek) ke
**Firestore → Rules → Edit rules → Publish**.

Inti aturan: hanya pemilik UID yang dapat membaca/mengubah data di
`users/{uid}/...`, jumlah/nominal divalidasi tipe dan rentangnya, audit log
bersifat tambah-saja.

## Langkah 6 — Terapkan Composite Indexes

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

## Langkah 7 — Verifikasi

1. Jalankan aplikasi → login dengan email → daftar akun baru.
2. Pastikan di Firestore muncul `users/{uid}` berisi `accounts` (Saldo & Cash)
   dan `categories` (kategori bawaan).
3. Coba login Google di perangkat fisik (butuh Play Services).

## Catatan penting

- **Jangan pernah commit `google-services.json`` ke repositori publik**
  (`.gitignore` sudah mengecualikannya).
- Login Google di **emulator tanpa Google Play** akan gagal — gunakan
  perangkat fisik atau emulator dengan Play Store.
- Bila menambah SHA-1 rilis, tambahkan juga fingerprint keystore produksi
  di Project settings sebelum membuat signed APK.
