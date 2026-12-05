# Perubahan App Legaloo: Gamifikasi, Profil, Course & Notifikasi

Versi 1 · 4 Desember 2026 · Repo `Legaloo-App` (Android, Jetpack Compose). Belum di-commit.

## Ringkasan

| Area | Yang baru | Status data |
|---|---|---|
| Koin | 1 bintang = 10 koin, hanya selisih bintang dari rekor sebelumnya. Animasi koin terbang ke dompet. | Di HP (per akun) |
| Streak | Streak mingguan dari `streakCount` yang ada: hari ke-3 ×1,5, hari ke-5 ×2, reset tiap Senin. | Dari server (sudah ada) |
| Toko bingkai | Segmen kecil persegi di Beranda, popup toko 6 bingkai (100–500 koin). | Di HP (per akun) |
| Profil | Foto + bingkai, nama, biodata yang bisa diedit, streak, bintang, koin, pemilih bingkai. | Bio & bingkai di HP |
| Course | Animasi kecil di setiap aksi; level baru "Ayo Praktik Aturan!" (drag & drop) di SD bab 1 sebelum ujian. | Level di HP |
| Notifikasi | Pengingat belajar sungguhan (alarm), tidak dikirim kalau target hari itu sudah tercapai. | Di HP (tidak butuh backend) |

Semua yang "di HP" sudah disiapkan untuk pindah ke database. Kontraknya ada di `data/GamificationApi.kt`, dan prompt
untuk tim backend ada di `docs/gamifikasi/PROMPT-backend.md`.

---

## 1. Koin & streak

**Aturan** (`data/Gamification.kt`, `CoinRules`):

- Koin = (bintang baru − rekor sebelumnya) × 10 × multiplier. Main ulang dengan bintang yang sama = 0 koin.
- Streak mingguan = `min(streakCount, hari ke-berapa sejak Senin WIB, 5)`.
- Multiplier: ×1 (0–2 hari), ×1,5 (3–4 hari), ×2 (5 hari).
- Berlaku untuk bintang dari level (unit 3, praktik), ujian (unit 5), dan Mode Hakim, online maupun offline.
- Setiap sumber bintang (`level:<id>`, `judge:<id>`) dicatat bintang yang sudah dibayar, jadi hasil yang terkirim
  dua kali (sync offline, retry) tidak dibayar dua kali.
- Poin lama (`Points`, 10 per level selesai) **dihapus** dan diganti koin.

**Animasi** (`ui/components/Gamification.kt`, `CoinRewardOverlay`):

- Muncul di atas layar mana pun (hasil level, hasil ujian, Mode Hakim) setiap kali koin didapat.
- Bintang hasil muncul dulu, lalu label "+30 koin" (dan "🔥 Bonus streak 3 hari ×1,5" kalau ada), 10 koin terbang
  melengkung ke dompet di kanan atas, dan angka dompet bertambah setiap koin mendarat.
- Layar hasil level juga menulis "+30 koin masuk dompet" setelah animasi selesai.

**Beranda:** kartu "DOMPET KOIN" menampilkan saldo, 5 titik streak minggu ini, multiplier aktif, dan berapa hari lagi
menuju bonus berikutnya.

## 2. Toko bingkai

- Tile persegi "TOKO Bingkai" di Beranda (bergoyang sesekali untuk menarik perhatian). Ketuk → popup toko.
- 6 bingkai (`BorderCatalog`):

| Bingkai | Jenis | Harga |
|---|---|---|
| Biru Legaloo | Polos | 100 |
| Merah Semangat | Polos | 150 |
| Hijau Daun | Polos | 200 |
| Senja | Gradien | 350 |
| Pelangi | Gradien | 450 |
| Malam Berbintang | Motif bintang | 500 |

- Tombol per bingkai: **BELI** (koin cukup), abu-abu (kurang, baris bergoyang dan muncul "Koinmu kurang N"),
  **PAKAI**, atau **DIPAKAI**. Bingkai gradien dan bintang berputar pelan.
- Toko juga bisa dibuka dari kartu koin di Profil dan dari pemilih bingkai.

## 3. Profil

- Foto profil (kamera atau galeri, seperti sebelumnya) dengan bingkai yang sedang dipakai.
- "Ganti foto · Pilih bingkai" di bawah foto. Pemilih bingkai menampilkan bingkai yang dimiliki + "Tanpa bingkai" +
  tombol ke toko. Opsi "Pilih bingkai" juga ada di sheet ganti foto.
- Nama, email, **BIODATA** (ketuk untuk mengedit, maks. 120 karakter), jenjang pendidikan.
- Kartu statistik: hari streak, **bintang** (total dari server), **koin**. Angkanya menghitung naik dan kartunya muncul
  bergantian.

## 4. Course

### Animasi kecil di setiap aksi

- Pindah step: geser dari kanan (LANJUT) atau kiri (KEMBALI).
- Opsi kuis: membesar sedikit saat dipilih; setelah PERIKSA jawaban benar berdenyut dan diberi ✓, pilihan salah
  bergoyang dan diberi ✕.
- Pak Singa melompat dan balon ucapannya muncul setiap kali pesannya berubah.
- Peta level: node muncul bergantian saat peta dibuka.
- Beranda: kartu muncul bergantian dari bawah.
- Bottom bar: ikon tab yang dipilih melompat sekali.
- Foto profil "memantul" saat diketuk.

### Level drag & drop baru (SD bab 1)

- "Ayo Praktik Aturan!" (unit **Praktik**, ikon tangan) ditaruh tepat sebelum Ujian di bab "Mengenal Aturan dan Hukum".
- Isi: 1 bacaan singkat + 3 tantangan drag & drop:
  1. Buang bungkus jajan → tempat sampah (scene kelas baru `CLASSROOM`, tutup tempat sampah terbuka + kilau).
  2. Kembalikan buku → rak buku (scene `CLASSROOM`).
  3. Bantu Rina menyeberang → zebra cross (scene `CROSSING_STREET` yang sudah ada).
- Bintang memakai aturan PRACTICE (3/3 = 3 bintang) dan memberi koin.
- Sementara backend belum punya level ini, app menambahkannya sendiri (`data/LocalLevels.kt`) dan menyimpan bintangnya
  di HP. Ujian bab 1 **ditampilkan** terkunci sampai level ini selesai (hanya tampilan; server belum menegakkannya).
- Siap untuk database: `unitKind` baru `PRACTICE`, scene `CLASSROOM`, reaksi `DROP_IN` dan `MESSY` sudah dikenali app
  kalau datang dari server. Isi level dalam format seed: `docs/gamifikasi/level-praktik-sd-bab1.json`.

## 5. Notifikasi pengingat belajar

- Layar Pengingat Belajar (mockup tetap dipertahankan: pratinjau, jam, hari, gaya pesan, dialog izin) sekarang
  **menyimpan** pengaturan dan memasang alarm sungguhan (`notifications/ReminderScheduler.kt`).
- Saat diaktifkan: dialog penjelasan app, lalu dialog izin asli Android (Android 13+).
- SIMPAN PENGINGAT → "Pengingat berikutnya: Senin, 19.00". Mematikan switch langsung membatalkan alarm.
- Alarm tepat waktu kalau "Alarm & pengingat" diizinkan (ada tombol ke pengaturannya); kalau tidak, Android bisa
  mengirimnya beberapa menit terlambat.
- **Tidak dikirim** kalau hari itu target streak sudah tercapai (level/ujian/kasus Hakim selesai, atau target menit
  harian dari server sudah penuh), atau user sudah logout.
- Alarm dipasang ulang setelah HP restart, ganti jam/zona waktu, dan update app.
- Pesan "Pak Singa" memakai streak asli user.
- Izin baru di manifest: `SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`.

---

## File

**Baru**

| File | Isi |
|---|---|
| `data/Gamification.kt` | `CoinRules`, `BorderCatalog`, `CoinWallet` (dompet per akun), `StudyLog` |
| `data/GamificationApi.kt` | Kontrak endpoint backend + DTO, flag `ENABLED = false` |
| `data/LocalLevels.kt` | Level praktik SD bab 1 (sementara) + `PracticeSamples` |
| `notifications/ReminderScheduler.kt` | Pengaturan, alarm, `ReminderReceiver`, `BootReceiver` |
| `ui/components/Gamification.kt` | Ikon koin, chip dompet, bingkai avatar, overlay animasi koin |
| `ui/components/BorderStore.kt` | Popup toko bingkai |
| `test/.../GamificationTest.kt` | 12 tes: aturan koin, streak, katalog, jadwal pengingat, level praktik |

**Diubah:** `MainActivity`, `AndroidManifest.xml`, `Models.kt` (`UnitKind.PRACTICE`), `Stars.kt` (scene/reaksi baru),
`LegalooRepository`, `SessionStore`, `LessonViewModel`, `JudgeViewModel`, `HomeScreen`, `ProfileScreen`,
`ReminderScreen`, `LessonScreen`, `DragQuizStep`, `CourseContentScreen`, `LegalooBottomBar`, `ProfileStatsTest`,
`ProfileScreenTest`. **Dihapus:** `data/Points.kt`.

## Verifikasi

- `./gradlew testDebugUnitTest`: 105 tes lulus (12 baru). `assembleDebug` dan kompilasi tes instrumentasi berhasil.
- Dicoba di emulator: Beranda (dompet + tile toko), popup toko, Profil, peta SD bab 1 dengan node Praktik, scene kelas,
  drag benar (tutup tempat sampah, konfeti, "Tertib!"), dan animasi koin terbang ke dompet setelah 3 bintang.
- **Belum dicoba:** alarm yang benar-benar berbunyi pada jamnya (hanya perhitungan jadwal yang dites), beli/pakai
  bingkai lewat ketukan, edit biodata, dan koin dari ujian/Mode Hakim di perangkat.

## Batasan sampai backend siap

- Koin, bingkai, biodata, dan bintang level praktik hanya ada di HP itu. Hapus data app/ganti HP = hilang.
- Koin dihitung di app, jadi secara teknis bisa diakali. Setelah backend siap, server yang menghitung.
- Bintang level praktik belum masuk total bintang/leaderboard server.
- Tanda "sudah belajar hari ini" untuk pengingat disimpan per HP, belum per akun. Kalau satu akun sudah belajar,
  akun lain yang login di HP yang sama juga dianggap sudah belajar, sehingga pengingatnya hari itu tidak dikirim.
- Layar Pengingat belum memberi tahu kalau pengingat hari ini akan dilewati karena sudah belajar. Snackbar tetap
  menampilkan "Pengingat berikutnya: <hari ini>", padahal notifikasinya tidak akan muncul.
- Koin hanya dibayar untuk bintang yang didapat **setelah** update ini (bintang lama tidak dibayar mundur di HP; usulan
  migrasi di server ada di prompt backend, Bagian 6).
