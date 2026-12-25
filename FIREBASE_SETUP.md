# Panduan Konfigurasi Firebase — Transaction Flow

Aplikasi ini **tidak memiliki login/registrasi**. Pengguna langsung memakai
aplikasi tanpa memasukkan identitas. Firebase dipakai untuk dua hal:

1. **Anonymous Authentication otomatis & tersembunyi** — membuat UID cloud
   per instalasi untuk mengisolasi data (tanpa halaman login, tanpa tombol).
2. **Cloud Firestore** — cadangan/sinkronisasi otomatis data (arsitektur
   offline-first: semua data utama tersimpan di database lokal Room).

## Langkah di Firebase Console

1. **Authentication → Sign-in method → aktifkan "Anonymous"**.
   Ini satu-satunya provider yang dibutuhkan. Tidak perlu Email/Password,
   Google, Phone, maupun Apple.
2. **Firestore Database → Create database** (pilih lokasi, mis. `asia-southeast2`).
   Mulai dalam mode production lalu terbitkan rules di bawah.
3. **Terbitkan Security Rules**: salin isi `firestore.rules` ke
   Console → Firestore → Rules → Publish. (Atau `firebase deploy --only firestore:rules`.)
4. **Composite index** (opsional, hanya untuk query lama):
   `firestore.indexes.json` dapat diterbitkan dengan
   `firebase deploy --only firestore:indexes`.
5. `app/google-services.json` harus dari aplikasi Android terdaftar dengan
   package name **`com.fantrative.transaction.flow`** (sudah disertakan).

## Catatan penting

- **Tanpa langkah 1–3**, aplikasi tetap berfungsi 100% secara lokal
  (indikator di Dashboard menampilkan "Tersimpan lokal"/"Mode Offline");
  sinkronisasi cloud otomatis aktif begitu konfigurasi selesai.
- Identitas anonim tersimpan pada data aplikasi. **Bila data aplikasi
  dihapus atau aplikasi diinstal ulang, identitas anonim tidak dapat
  dipulihkan** — data cloud sebelumnya tidak lagi dapat diakses dari
  instalasi baru (ini keterbatasan bawaan anonim tanpa akun).
  Gunakan fitur Backup & Restore di dalam aplikasi untuk berpindah perangkat.
- Versi library terkunci: Firebase BoM 33.7.0 + google-services 4.6.0
  (BoM 35.x memerlukan metadata Kotlin 2.4 yang belum cocok dengan
  Kotlin 2.1.0 proyek ini).
