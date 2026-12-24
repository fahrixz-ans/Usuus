# Panduan Pengujian — Transaction Flow

## Yang sudah dijalankan saat proyek dibangun

| Perintah | Hasil |
| --- | --- |
| `./gradlew :app:compileDebugKotlin` | 0 error |
| `./gradlew :app:assembleDebug` | APK debug berhasil (±70 MB) |
| `./gradlew :app:testDebugUnitTest` | **46/46 test lulus** |
| `./gradlew :app:assembleDebugAndroidTest` | UI test terkompilasi |

Cakupan unit test (folder `app/src/test`):

- `BalanceEngineTest` — saldo hanya berubah sekali; pemasukan/pengeluaran
  hanya pada akun terpilih; transfer dikecualikan dari pemasukan/pengeluaran;
  validasi pasangan transfer; riwayat saldo berjalan.
- `ReminderGateTest` — pengingat 21.00 TIDAK tampil bila transaksi hari itu
  sudah dicatat (termasuk transfer); transaksi kemarin tetap memicu pengingat.
- `BudgetEvaluatorTest` — level 75/90/100; penghitungan periode; anggaran per
  kategori termasuk split; anti-notifikasi-ganda (level naik / periode baru).
- `DuplicateDetectorTest` — jendela waktu, nominal sama, transfer dikecualikan.
- `ReportAggregatorTest` — rentang periode harian/mingguan/bulanan, perbandingan
  bulan sebelumnya, per kategori, pengelompokan per tanggal.
- `DebtCalculatorTest` — status lunas, sisa, jadwal cicilan, total piutang aktif.
- `PlanningEnginesTest` — progres tabungan, estimasi tanggal tercapai,
  rekomendasi anggaran (margin 10%), net worth.
- `CoreUtilsTest` — format/parse Rupiah, validasi email/password/nominal.
- `VoiceParserTest` — "25 ribu", "1,5 juta", "50rb", jenis transaksi, "kemarin".
- `BackupCodecTest` — checksum terverifikasi; payload yang diubah DITOLAK;
  relasi antar data diperiksa; transfer yatim dilaporkan.

## Yang perlu dijalankan di perangkat/emulator Anda

```bash
./gradlew connectedDebugAndroidTest   # UI test (LoginScreenTest, dst.)
```

Skenario UI test yang tersedia:
- `LoginScreenTest` — tombol nonaktif saat form kosong; email tidak valid
  menampilkan "Format email tidak valid."; form valid mengaktifkan tombol.
- `MainNavigationTest` — lima navigasi utama tampil; perpindahan tab bekerja.
- `DesignSystemTest` — empty state & item transaksi menampilkan teks benar.

## Skenario manual penting (checklist QA)

1. **Isolasi data**: Pengguna A tidak dapat membaca data Pengguna B
   (uji dengan dua akun + Firestore rules aktif).
2. **Belum login**: tidak dapat mencatat transaksi (layar menampilkan
   "Silakan login terlebih dahulu.").
3. **Login Google** di perangkat fisik (butuh SHA-1 di Firebase Console).
4. **Login email + verifikasi** → reset password dari layar lupa password.
5. **Saldo hanya berubah sekali**: catat pengeluaran Rp50.000 lalu periksa
   saldo beranda dan laporan (transfer TIDAK muncul di pemasukan/pengeluaran).
6. **Ubah/hapus transaksi** → laporan, grafik, dan saldo ikut menyesuaikan.
7. **Pengingat 21.00**: pastikan tidak muncul bila transaksi hari itu sudah
   dicatat (setel ulang jam perangkat ke 20.59 untuk uji).
8. **Offline**: matikan internet → catat transaksi → nyalakan kembali →
   data tersinkron (cache persisten Firestore).
9. **Backup → restore** dengan mode "Gabungkan" (anti duplikat) dan
   "Ganti Semua"; uji passphrase salah ditolak.
10. **PIN salah 5×** → terkunci 60 detik (uji di layar Keamanan).
11. **Biometrik**: aktifkan setelah PIN aktif; buka dengan sidik jari.
12. **OCR & suara**: ambil struk / tekan mic → hasil HANYA draf; simpan
    hanya setelah konfirmasi; deteksi duplikat muncul saat nominal sama.

## Uji Firestore Security Rules (opsional, via emulator)

```bash
npm install -g firebase-tools
firebase setup:emulators:firestore
firebase emulators:exec --only firestore --project demo-tf "echo 'Emulator siap'"
```

Aturan di `firestore.rules` dapat diuji lebih lanjut dengan
`@firebase/rules-unit-testing` bila ingin CI penuh (di luar cakupan awal ini).
