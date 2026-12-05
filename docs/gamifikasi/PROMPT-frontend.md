# Prompt: Replikasi Gamifikasi, Profil, Course & Notifikasi di App Android Legaloo

> **Cara pakai:** salin semua isi di bawah garis ini ke Claude Code (atau AI coding agent lain) yang dibuka di root repo
> `Legaloo-App`, mulai dari commit `6e2425a` ("Merge main (Profil + kamera) ke feature/stars-games") atau turunannya.
> Kerjakan per bagian, build + tes setelah setiap bagian. Kalau kodenya sudah bisa di-merge langsung dari repo
> kami, itu lebih cepat. Prompt ini untuk membangun ulang dari awal dengan hasil yang sama.

---

Kamu bekerja di app Android **Legaloo** (Kotlin, Jetpack Compose, Material 3, package `org.ambatujudge.legaloo`).
App ini mengajarkan hukum ke siswa SD/SMP/SMA: course per bab, level berbintang, Mode Hakim, profil dengan foto
kamera/galeri, dan layar Pengingat Belajar yang masih mockup. Data course/progress datang dari backend lewat
`LegalooRepository` (offline-first, cache Room, antrean `/sync`).

Tugasmu menambahkan fitur berikut **di frontend saja**, dengan data disimpan di HP (SharedPreferences, per akun
email) tapi disiapkan untuk pindah ke database. Jangan ubah backend. Jangan commit.

Sebelum mulai, baca: `data/Models.kt`, `data/Stars.kt`, `data/Points.kt`, `data/LegalooRepository.kt`,
`data/SessionStore.kt`, `viewmodel/LessonViewModel.kt`, `viewmodel/JudgeViewModel.kt`, `MainActivity.kt`,
`ui/screens/HomeScreen.kt`, `ProfileScreen.kt`, `ReminderScreen.kt`, `LessonScreen.kt`, `DragQuizStep.kt`,
`CourseContentScreen.kt`, `ui/components/LegalooBottomBar.kt`. Ikuti gaya kode dan tema yang sudah ada
(`LegalooCard`, warna tema, font). Teks UI dalam Bahasa Indonesia.

## Bagian 1 — Aturan koin, katalog bingkai, dompet (`data/Gamification.kt`, baru)

1. `val WIB = ZoneId.of("Asia/Jakarta")`, `fun todayWib(): LocalDate`.
2. `object CoinRules`:
   - `COINS_PER_STAR = 10`, `WEEKLY_STREAK_MAX = 5`.
   - `weeklyStreak(streakCount, today = todayWib()) = min(streakCount, today.dayOfWeek.value /* Senin=1 */, 5)`.
     Ini memakai `UserProgress.streakCount` yang sudah ada dari server (jangan diganti). Artinya dalam satu minggu
     streak maksimal 5 dan mulai ulang tiap Senin.
   - `multiplier(weekly)`: ≥5 → 2.0, ≥3 → 1.5, selain itu 1.0.
   - `coinsFor(previousBest, newBest, weeklyStreak)`: hanya **selisih** bintang yang dibayar:
     `max(0, newBest - previousBest) * 10 * multiplier`, dibulatkan. Contoh: 0→3 di hari ke-1 = 30; 2→3 = 10;
     3→3 = 0; 0→1 di hari ke-3 = 15; 0→3 di hari ke-5 = 60.
   - `multiplierLabel(1.5) = "×1,5"`, `multiplierLabel(2.0) = "×2"`.
3. Bingkai avatar:
   - `sealed interface BorderStyle { Solid(color: Long); Gradient(colors: List<Long>); StarPattern(base, accent, star) }`
     (warna ARGB `Long`, supaya model bebas dari Compose).
   - `enum BorderTier { SIMPLE, GRADIENT, PATTERN }`,
     `data class AvatarBorder(id, name, price, tier, style)`.
   - `object BorderCatalog { val all; fun byId(id) }` berisi tepat:

   | id | Nama | Harga | Gaya |
   |---|---|---|---|
   | `solid_blue` | Biru Legaloo | 100 | Solid `0xFF1F4FA3` |
   | `solid_red` | Merah Semangat | 150 | Solid `0xFFD93A3A` |
   | `solid_green` | Hijau Daun | 200 | Solid `0xFF2E9E5B` |
   | `gradient_sunset` | Senja | 350 | Gradient `FAB826, F0629B, 7B4FB8, FAB826` |
   | `gradient_rainbow` | Pelangi | 450 | Gradient `D93A3A, FAB826, 2E9E5B, 1F9BD9, 7B4FB8, D93A3A` |
   | `pattern_stars` | Malam Berbintang | 500 | StarPattern base `1B2A4E`, accent `3A5BA8`, star `FAB826` |

4. State dompet:
   - `data class WalletState(coins = 0, ownedBorders: Set<String> = emptySet(), equippedBorder: String? = null,
     bio = "", paidStars: Map<String, Int> = emptyMap())`. `paidStars` = bintang yang sudah dibayar per sumber
     (`"level:<id>"`, `"judge:<caseId>"`), supaya hasil yang terkirim dua kali (retry, sync offline) tidak dibayar
     dua kali.
   - `data class CoinReward(coins, newStars, multiplier, weeklyStreak, balanceBefore, balanceAfter)`,
     `sealed interface PurchaseResult { Bought; AlreadyOwned; NotEnoughCoins(missing); Unknown }`,
     `const val BIO_MAX = 120`.
5. `object CoinWallet`:
   - SharedPreferences `legaloo_wallet`, key `"wallet_" + email.lowercase()` (atau `guest`), simpan JSON.
   - `val state: StateFlow<WalletState>`, `val rewards: SharedFlow<CoinReward>` (untuk animasi).
   - `init(context)`, `reload()` (dipanggil saat login/logout dari `SessionStore.save/clear`).
   - `awardStars(source, previousBest, newBest, streakCount): CoinReward?`: baseline =
     `max(previousBest, paidStars[source] ?: 0)`; kalau koin > 0, tambah saldo, simpan `paidStars[source] = newBest`,
     emit ke `rewards`, kembalikan reward. Kalau 0, kembalikan null.
   - `buy(id)`, `equip(id?)` (null = tanpa bingkai, hanya bingkai yang dimiliki), `updateBio(text)` (trim, potong ke 120).
6. `object StudyLog` (prefs `legaloo_study_log`): menandai "sudah belajar hari ini" untuk notifikasi.
   - `markStudiedToday()` menyimpan tanggal WIB hari ini.
   - `onProgress(progress: UserProgress)`: simpan `streakCount`; kalau target menit harian sudah penuh atau entri
     hari ini di `progress.week` sudah completed, tandai belajar hari ini.
   - `studiedToday(context)`, `streak(context)` (bisa dipanggil dari BroadcastReceiver tanpa `init`).
7. Hapus `data/Points.kt` dan semua pemakaiannya: **koin menggantikan poin**.

`data/GamificationApi.kt` (baru): `const val ENABLED = false`, konstanta endpoint (`/me/wallet`, `/me/profile`,
`/store/borders`, `/store/borders/{id}/buy`), DTO `WalletDto`, `ProfileUpdateRequest`, `BorderDto`,
`CoinsEarnedDto`, dan komentar langkah migrasi. Belum dipanggil di mana pun. Kontraknya harus cocok dengan
`docs/gamifikasi/PROMPT-backend.md`.

## Bagian 2 — Membayar koin

- `LegalooRepository.awardStars(source, prev, new)`: panggil `StudyLog.markStudiedToday()` lalu
  `CoinWallet.awardStars(..., progress.streakCount)`. Panggil `StudyLog.onProgress` di setiap tempat progress
  diperbarui (refresh dan apply update).
- `LessonViewModel.finish()`: untuk unit yang memberi bintang, hitung bintang, bandingkan dengan bintang terbaik
  sebelumnya dari node level, panggil `awardStars("level:$id", ...)`, simpan reward di `LessonResult.coins`.
  Unit materi (tanpa bintang) hanya `markStudiedToday()`.
- Ujian (`submitExam`) dan `JudgeViewModel` (`"judge:$caseId"`): bayar koin di jalur online, offline, dan fallback
  offline saat error.

## Bagian 3 — Komponen UI (`ui/components/Gamification.kt`, baru)

- `CoinGold`, `CoinIcon(size)` (koin emas digambar di Canvas dengan bintang di tengah), `formatCoins(1250) = "1.250"`.
- `WalletChip(coins)`: pil dengan koin + angka; angkanya beranimasi (`tween(600)`) dan chip memantul saat bertambah.
- `Modifier.avatarBorder(border, width, default, spin)`: Solid = cincin satu warna; Gradient = `sweepGradient`
  yang berputar pelan (9 detik/putaran, `rememberBorderSpin()`); StarPattern = cincin gelap dengan bintang-bintang
  kecil emas. `BorderPreview(border, size)` untuk daftar.
- `CoinRewardOverlay()` dipasang **sekali** di atas seluruh app (`MainActivity`, di dalam `Box` di atas
  `Scaffold`), mengumpulkan `CoinWallet.rewards` dalam antrean. Untuk tiap reward:
  1. tunggu 900 ms (biar bintang hasil muncul dulu);
  2. tampilkan chip dompet di kanan atas dan label "+N koin" di tengah, ditambah badge
     "🔥 Bonus streak X hari ×1,5" kalau multiplier > 1;
  3. 10 koin terbang (jeda 70 ms antar koin, 650 ms per koin) melengkung (Bézier) dari tengah ke chip; saldo chip
     bertambah setiap koin mendarat;
  4. tahan ~900 ms lalu fade out.

## Bagian 4 — Toko bingkai

- `ui/components/BorderStore.kt`: `BorderStoreDialog(onDismiss, avatar)`. Dialog dengan animasi masuk, saldo di
  atas, baris per tier ("Polos", "Gradien", "Motif"). Tombol per baris: **BELI** (harga), abu-abu bila koin
  kurang (baris bergoyang + pesan "Koinmu kurang N koin"), **PAKAI**, atau **DIPAKAI**. Bingkai yang baru dibeli
  "pop" dan langsung bisa dipakai.
- Beranda: baris `WalletAndStoreRow` di bawah kartu utama:
  - kiri, kartu "DOMPET KOIN": saldo, 5 titik streak minggu ini (terisi sesuai `weeklyStreak`), label
    multiplier aktif, dan petunjuk "N hari lagi untuk bonus ×1,5 / ×2";
  - kanan, tile **persegi** kecil "TOKO / Bingkai" yang bergoyang sesekali; ketuk → `BorderStoreDialog`.
  - Kartu-kartu Beranda masuk bergantian dari bawah (`Modifier.enterUp(index)`).

## Bagian 5 — Profil

`ProfileScreen.kt` (`ProfileContent` dipakai juga oleh tes UI, jadi tambahkan parameter baru sebagai opsional):

- Ganti `points` → `coins` dan `completedLevels` → `totalStars` (total bintang dari server).
- Foto profil (kamera/galeri yang sudah ada) memakai `avatarBorder` dari bingkai yang dipakai, "memantul" saat diketuk.
- Di bawah foto: tautan "Ganti foto · Pilih bingkai". Sheet pemilih bingkai: "Tanpa bingkai" + bingkai yang dimiliki
  + tombol ke toko. Tambahkan opsi "Pilih bingkai" juga di sheet ganti foto.
- Bagian **BIODATA**: teks bio (atau placeholder), ketuk → dialog edit dengan counter `n/120`, simpan ke
  `CoinWallet.updateBio`.
- Tiga kartu statistik: streak (hari), bintang, koin. Kartu muncul bergantian dan angkanya menghitung naik; ketuk
  kartu koin → toko.
- Perbarui `ProfileStatsTest` (hapus tes poin) dan `ProfileScreenTest` (parameter baru).

## Bagian 6 — Level drag & drop baru di SD bab 1 (`data/LocalLevels.kt`, baru)

Level "**Ayo Praktik Aturan!**" diletakkan tepat sebelum Ujian di course SD nomor 1 ("Mengenal Aturan dan Hukum").
Karena backend belum punya, app menyisipkannya sendiri; nanti server cukup mengirim level dengan
`unitKind = PRACTICE`.

- `Models.kt`: tambah `UnitKind.PRACTICE`; `givesStars` = QUIZ, PRACTICE, EXAM. `Stars.kt`: PRACTICE memakai
  aturan bintang praktik (3 benar = 3 bintang, 2 = 2, ...).
- `LocalLevels`: prefs `legaloo_local_levels`, `levelId(courseId) = -1000 - courseId`, `isLocal(id) = id <= -1000`,
  `appliesTo(course) = educationLevel == "SD" && number == 1`, `bestStars(id)` (default -1), `complete(id, stars)`
  (simpan rekor, kembalikan rekor lama).
- `withPracticeLevel(course, best)` (internal, murni, dites):
  - sisipkan node sebelum node EXAM (tidak dobel kalau dipanggil dua kali);
  - state: COMPLETED kalau `best >= 0`; ACTIVE kalau level sebelumnya COMPLETED; selain itu LOCKED;
  - kalau praktik belum selesai dan ujian ACTIVE, **tampilkan** ujian sebagai LOCKED;
  - `maxStars += 3`, `stars += max(best, 0)`, hitung ulang `progress`.
- Repository: simpan list asli di `serverCourses`, dan setiap kali menerbitkan course lewat `publish(list)` yang
  memanggil `LocalLevels.inject`. `getLesson(id)` mengembalikan `LocalLevels.lesson(courseId)` untuk id lokal.
  `LessonViewModel.finish()` untuk id lokal: `complete`, refresh, lalu bayar koin `"level:$id"`.
- Isi lesson (`modeLabel` "MODE PRAKTIK"): 1 step bacaan "Aturan ada di mana-mana" (poin kunci: buang sampah pada
  tempatnya, kembalikan barang ke tempat semula, menyeberang di zebra cross), lalu 3 step drag:

  | # | Scene | Item | Zona (x, y, w, h — pecahan layar) |
  |---|---|---|---|
  | 1 | `CLASSROOM` | `trash` "bungkus jajan" (0.5, 0.97) | jendela (0.37,0.06,0.26,0.34) MESSY · kolong meja (0.35,0.62,0.3,0.2) MESSY · **tempat sampah** (0.74,0.5,0.24,0.4) DROP_IN |
  | 2 | `CLASSROOM` | `book` "buku" (0.5, 0.97) | **rak buku** (0.02,0.18,0.25,0.6) DROP_IN · kolong meja MESSY · tempat sampah MESSY |
  | 3 | `CROSSING_STREET` | `rina` "Rina" (0.2, 0.36) | kiri (0,0.38,0.39,0.42) CAR_HONK · **zebra** (0.4,0.38,0.2,0.42) SAFE_CROSS · kanan (0.61,0.38,0.39,0.42) CAR_HONK |

  Pertanyaan dan feedback ada di `docs/gamifikasi/level-praktik-sd-bab1.json` (format seed yang sama).
- `DragScenes`: tambah scene `CLASSROOM` dan reaksi `DROP_IN` (benar) serta `MESSY` (salah), dan daftarkan di set
  yang dipakai `canDraw`.
- `DragQuizStep.kt`: gambar scene kelas di Canvas (dinding, lantai, jendela, jam, rak buku dengan celah, meja, tempat
  sampah bertutup), sprite `drawTrash`/`drawBook` sesuai `item.id`. Reaksi DROP_IN: item bergerak ke zona dan
  mengecil; tutup tempat sampah terbuka + kilau **hanya** kalau zonanya tempat sampah (`zone.x > 0.6`). Badge benar
  di kelas: "Tertib! 👍".
- Peta course: label "Praktik" + ikon `TouchApp` untuk PRACTICE.

## Bagian 7 — Animasi kecil di setiap aksi

- `LessonScreen`: `AnimatedContent` geser antar step (kanan saat LANJUT, kiri saat KEMBALI). Opsi kuis membesar
  sedikit saat dipilih; setelah PERIKSA jawaban benar berdenyut + ikon ✓, pilihan salah bergoyang + ikon ✕. Maskot
  melompat dan balonnya pop setiap pesannya berubah. Layar hasil menampilkan "+N koin masuk dompet" setelah 3800 ms
  (setelah overlay koin selesai, supaya tidak bertumpuk).
- `CourseContentScreen`: node level muncul bergantian.
- `LegalooBottomBar`: ikon tab yang dipilih melompat sekali (−8dp lalu spring).

## Bagian 8 — Notifikasi pengingat yang benar-benar jalan

**Jangan hapus mockup** di `ReminderScreen` (pratinjau notifikasi, pilihan jam, hari, gaya pesan, dialog izin).
Sambungkan saja ke penyimpanan dan alarm.

- `notifications/ReminderScheduler.kt` (baru):
  - `ReminderMessage(label, title, body)` dengan `bodyFor(streak)` mengganti `{streak}`. Tiga pesan: Ramah
    ("Waktunya belajar hukum! 📚"), Pak Singa ("Pak Singa kangen kamu! 🦁" / "Ayo kita lanjut, jangan putus streak
    {streak} harimu!"), Singkat ("Streak-mu menunggu 🔥" / "Belajar 10 menit hari ini yuk.").
  - `ReminderSettings(enabled, hour, minute, days: Set<Int> /* 0 = Senin */, messageIndex)`.
  - `ReminderScheduler` (prefs `legaloo_reminder`): `load`, `save` (mengembalikan waktu trigger berikutnya),
    `reschedule`, `canBeExact`, `describe(trigger) = "Senin, 19.00"`, dan `nextTrigger(settings, now)` murni:
    hari terpilih berikutnya pada jam itu, lewati waktu yang sudah lewat (termasuk tepat sama), null kalau tidak ada
    hari.
  - Pakai `AlarmManager.setExactAndAllowWhileIdle` kalau `canScheduleExactAlarms()`, kalau tidak
    `setAndAllowWhileIdle`. Satu PendingIntent (request code tetap), batalkan saat dimatikan.
  - `ReminderReceiver`: tampilkan notifikasi (lewat `NotificationHelper` yang ada) **hanya** kalau pengingat aktif,
    user login, dan `StudyLog.studiedToday` false; lalu jadwalkan alarm berikutnya.
  - `BootReceiver`: `reschedule` pada `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`,
    `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`.
- Manifest: daftarkan kedua receiver (`exported=false` untuk ReminderReceiver), izin `SCHEDULE_EXACT_ALARM` dan
  `RECEIVE_BOOT_COMPLETED`.
- `ReminderScreen`: muat pengaturan tersimpan; switch → dialog penjelasan yang sudah ada → `POST_NOTIFICATIONS`
  (Android 13+). Tampilkan tautan "BUKA PENGATURAN" kalau alarm tepat belum diizinkan. SIMPAN → simpan + snackbar
  "Pengingat berikutnya: Senin, 19.00". Catatan: "Pengingat tidak dikirim kalau kamu sudah belajar hari itu."
- `MainActivity`: `CoinWallet.init`, `StudyLog.init`, `LocalLevels.init`, `ReminderScheduler.reschedule`.

## Bagian 9 — Tes & definisi selesai

Buat `app/src/test/.../GamificationTest.kt` (JUnit, tanpa Android) yang mengecek:

- `weeklyStreak` (Senin=1, Rabu=3, Minggu dibatasi 5, streak pendek tetap pendek, 0 tetap 0);
- `multiplier` (2→1.0, 3→1.5, 4→1.5, 5→2.0) dan contoh `coinsFor` di Bagian 1; `multiplierLabel`;
- katalog: 3 polos, 2 gradien, 1 motif, termurah 100, motif 500, polos termahal < gradien termurah;
- `nextTrigger`: Senin 08.00 → Senin 19.00; Jumat 20.00 (hari kerja) → Senin depan 19.00; tepat 19.00 → besok;
  tanpa hari → null;
- `withPracticeLevel`: urutan id `[1,2,3,4,-1007,5]`, praktik ACTIVE dan ujian LOCKED, `maxStars` 9; praktik selesai
  (best 2) → ujian ACTIVE, stars +2; LOCKED kalau unit 4 belum selesai; tidak dobel; hanya SD bab 1;
- ketiga tantangan bisa digambar (`DragScenes.canDraw`), aturan bintang PRACTICE, `PRACTICE.givesStars`.

Selesai kalau:

- `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:compileDebugAndroidTestKotlin` sukses;
- di emulator: Beranda menampilkan dompet + tile toko; toko bisa beli/pakai; profil menampilkan bingkai, bio, dan
  3 statistik; SD bab 1 punya node Praktik sebelum Ujian; menyelesaikan level dengan 3 bintang memunculkan 30 koin
  terbang ke dompet; pengingat yang dijadwalkan 2 menit ke depan benar-benar muncul, dan tidak muncul kalau hari itu
  sudah menyelesaikan level.

Laporkan apa yang sudah dan belum dicoba di perangkat.
