# Panduan Pengujian — Transaction Flow

## Yang sudah dijalankan saat proyek dibangun (v1.2.0)

| Perintah | Hasil |
| --- | --- |
| `./gradlew :app:compileDebugKotlin` | 0 error |
| `./gradlew :app:assembleDebug` | APK debug berhasil (±68 MB) |
| `./gradlew :app:testDebugUnitTest` | **116/116 test lulus** |
| `./gradlew :app:assembleDebugAndroidTest` | UI test terkompilasi |
| GitHub Actions — Android CI | build APK + unit test lulus |

Cakupan unit test (folder `app/src/test`), termasuk fitur addendum:

- `BalanceEngineTest` — saldo hanya berubah sekali; pemasukan/pengeluaran
  hanya pada akun terpilih; transfer dikecualikan.
- `ReminderGateTest`, `BudgetEvaluatorTest`, `DuplicateDetectorTest`,
  `ReportAggregatorTest`, `DebtCalculatorTest`, `PlanningEnginesTest`,
  `CoreUtilsTest`, `VoiceParserTest`, `BackupCodecTest`, `ConflictPolicyTest`
  — mesin domain & kebijakan konflik sinkronisasi.
- **`AmountInputTest`** (addendum A) — saringan digit manual, pemisah ribuan,
  penolakan nol/negatif, anti-overflow 15 digit, jaminan nilai tampil =
  nilai tersimpan.
- **`StatementParsersCoreTest`** (addendum E) — nominal format Indonesia &
  internasional, desimal id/en, tiga gaya tanda negatif, simbol mata uang,
  tanggal numerik/tahun 2 digit/nama bulan id+en, waktu HH:mm/HH.mm/HHmmss,
  serial Excel.
- **`StatementTableAndDuplicateTest`** (addendum C/D/F) — deteksi kolom
  otomatis dari header id/en + sniffing data, arah debit/kredit TIDAK
  terbalik, baris gagal ditandai bukan disembunyikan, parser baris PDF/OCR,
  deteksi duplikat 5 lapis, statistik pratinjau.
- **`StatementFileParsersTest`** (addendum B/C/D/I) — CSV pembatas ;/,/tab +
  kutip ganda + BOM, CSV gaya bank Indonesia (debit/kredit) & gaya
  internasional (amount bertanda + kolom jenis), XLSX shared-string
  (fixture dibangun programatik), PDF digital terkompresi FlateDecode,
  PDF terenkripsi/rusak ditolak dengan pesan jelas, tabel PDF spasi rapat,
  OCR baris tunggal, format tak dikenal → pemetaan manual, validator
  ekstensi/MIME/ukuran/magic bytes, berkas rusak/terlalu besar/tanpa data.

## Uji manual yang perlu dijalankan di perangkat Anda

Skenario wajib addendum (nomor mengikuti daftar persyaratan I):

| # | Skenario | Status di sandbox |
| --- | --- | --- |
| 1–2 | Input pemasukan/pengeluaran manual TANPA lampiran | Logika divalidasi unit test; **perlu uji nyata di HP** |
| 3 | Input dengan foto struk (opsional) | Perlu perangkat |
| 4 | Input dengan file lampiran (opsional) | Perlu perangkat |
| 5–6 | Ubah tanggal & waktu transaksi (kini pakai pola sentuh interactionSource yang andal) | Perlu perangkat |
| 7 | Transaksi tanggal masa lalu (createdAt TIDAK ikut berubah) | Logika diuji (`addTransaction` menyimpan createdAt terpisah) |
| 8 | Impor CSV | ✅ unit test lulus |
| 9 | Impor XLSX | ✅ unit test lulus (fixture programatik) |
| 10 | Impor PDF digital | ✅ unit test lulus (PDF fixture terkompresi) |
| 11 | Impor PDF hasil scan via OCR (PdfRenderer + ML Kit) | Jalur kode ada; **perlu dokumen nyata di HP** |
| 12–13 | Format bank / e-wallet berbeda | Parser generik + deteksi otomatis teruji; **dukungan spesifik belum diklaim sampai diuji dengan e-statement asli** |
| 14 | Format belum dikenal → pemetaan kolom manual | ✅ unit test lulus |
| 15 | Deteksi duplikat | ✅ unit test lulus (5 lapis) |
| 16 | Perbaikan hasil ekstraksi di pratinjau | UI tersedia; perlu uji nyata |
| 17 | Impor saat offline (tetap tersimpan lokal) | Arsitektur offline-first (Room dulu → outbox); perlu uji nyata |
| 18 | Sinkronisasi hasil impor saat online | Mengikuti SyncWorker yang sudah ada; perlu uji nyata |
| 19 | File rusak | ✅ unit test lulus |
| 20 | File terlalu besar (>20 MB) | ✅ unit test lulus |
| 21 | Dokumen tanpa transaksi | ✅ unit test lulus |

Skenario perangkat lain yang tetap relevan dari versi sebelumnya:

- **Saldo hanya berubah sekali**: catat pengeluaran Rp50.000 lalu periksa
  saldo beranda dan laporan (transfer tidak muncul di pemasukan/pengeluaran).
- **Ubah/hapus transaksi** → laporan, grafik, dan saldo ikut menyesuaikan.
- **Pengingat 21.00** tidak muncul bila transaksi hari itu sudah dicatat.
- **Offline penuh**: matikan internet → catat transaksi & impor e-statement →
  semua tetap berfungsi; nyalakan internet → antrean sinkronisasi terkirim.
- **Backup → restore** mode "Gabungkan" (anti duplikat) & "Ganti Semua".
- **PIN salah 5×** → terkunci 60 detik; biometrik setelah PIN aktif.
- **OCR struk & suara** tetap berupa DRAF yang harus dikonfirmasi; dialog
  OCR kini punya fallback KETIK NOMINAL MANUAL.

## Uji Firestore Security Rules (opsional, via emulator)

```bash
npm install -g firebase-tools
firebase setup:emulators:firestore
firebase emulators:exec --only firestore --project demo-tf "echo 'Emulator siap'"
```

Aturan di `firestore.rules` dapat diuji lebih lanjut dengan
`@firebase/rules-unit-testing` bila ingin CI penuh.
