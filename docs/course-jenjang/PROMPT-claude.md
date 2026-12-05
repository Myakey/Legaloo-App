# Prompt Claude: Course 5-Unit, Materi per Jenjang & Fitur Lanjutan

File ini berisi prompt siap tempel untuk Claude Code. Jalankan **satu prompt per sesi** sesuai urutan di bawah.
Setelah setiap prompt selesai, review diff-nya, jalankan app, lalu commit sebelum lanjut ke prompt berikutnya.

Versi 2 · 2 Desember 2026. Versi ini menambahkan kondisi backend dan app terbaru, game interaktif (DRAG & SPOT),
aturan bintang per unit, serta prompt untuk Mode Hakim, Leaderboard, Chat, dan offline. Bagian **Addendum** di bawah
**menggantikan** isi Planning PDF yang bertentangan.

## File pendukung

Taruh semua file di folder repo `docs/course-jenjang/`:

| File | Isi |
|---|---|
| `Modul-Materi-Legaloo-SD-SMP-SMA.pdf` | Isi lengkap 19 bab, untuk dibaca manusia |
| `Planning-Fitur-Course-Jenjang.pdf` | Planning teknis v1 (24 Nov 2026), sumber kontrak API jenjang & ujian. **Sebagian sudah usang, lihat Addendum** |
| `materi-seed.json` | Isi materi dalam format mesin. Dipakai untuk seed dan mock |
| `ilustrasi/` | 95 file PNG (sd/, smp/, sma/). Path-nya sama dengan `imagePath` di seed dan di bucket Supabase |
| `PROMPT-claude.md` | File ini |

Base URL backend: `https://legaloo-backend.vercel.app` (dokumentasi interaktif di `/docs`, skema di `/openapi.json`).

## Aturan umum

Aturan ini sudah ditulis di setiap prompt, jadi tidak perlu ditambahkan lagi.

- Ubah hanya file yang disebut di prompt.
- Jika Planning PDF dan Addendum di file ini berbeda, **Addendum yang benar**.
- Ikuti gaya kode yang sudah ada:
  - Compose dan Material3
  - Komponen `LegalooCard`, `LegalooButton`, `pressClickable`, `LoadStatus`
  - Teks UI dalam Bahasa Indonesia
- Jangan memecah perilaku yang sudah ada. Step kind yang sudah jalan (`READ`, `EXAMPLES`, `QUIZ`, `SPOT`, `DRAG`) tetap jalan.
- Step dengan kind, scene, atau isi yang tidak dikenal **dilewati**, tidak boleh membuat app crash.
- Untuk build dari terminal Windows: set `JAVA_HOME` ke JDK bawaan Android Studio
  (`C:\Program Files\Android\Android Studio\jbr`) lalu jalankan `./gradlew test`.

---

## Kondisi saat ini (2 Desember 2026)

### Backend (sudah live)

- Auth, `/me`, `/me/progress`, `/courses`, lesson, `/complete`, chat, dan admin website (`/admin-ui`) untuk mengedit
  course, level, dan step tanpa update app.
- **Bintang:** `LevelNode.stars` (terbaik, 0–3), `Course.stars/maxStars`, `UserProgress.totalStars`.
- **Token Hakim:** `UserProgress.tokensLeft/tokensMax` (`tokensMax = 2 + min(streak, 5)`, reset tengah malam WIB).
- **`POST …/complete`** body `{attempts | correctCount, hintsUsed, minutesSpent, clientId}` → `{course, progress, stars, bestStars}`.
  Body lama `{correct, minutesSpent}` masih diterima.
- **Step `SPOT`** (MODE MAIN): `{instruction, scene, differences:[{spot,label,explanation}], maxMistakes, feedbackCorrect, feedbackWrong}`.
  Scene yang ada: `STREET` dengan spot `PEDESTRIAN_LIGHT`, `ZEBRA_CROSS`, `RIDER_HELMET`, `PASSENGER_HELMET`,
  `UNDERAGE_RIDER`, `PHONE_CROSSING`. `GET /admin/meta` mendaftar scene & spot.
- **Mode Hakim:** `GET /courses/{id}/judge`, `POST /judge/{caseId}/answer` (FULL dengan alasan + 1 token, atau VERDICT_ONLY).
- **Leaderboard:** `GET /leaderboard` (top 20 + posisi saya).
- **Offline:** `GET /content` (bundle semua course/level/step/kasus Hakim + `version`, ETag/304) dan `POST /sync` (antrean
  `LEVEL_COMPLETE` / `JUDGE_VERDICT`, maks. 100 event, idempoten lewat `clientId`).
- **Chat:** `POST /chat` body snake_case `{query, voice_mode}`, respons `text/plain` streaming.
- **Belum ada:** jenjang pendidikan, `unitKind`, step `IMAGE`/`CASE`/`DRAG`, endpoint ujian (`…/exam`). Semua itu
  bagian dari Prompt 0.

### App Android (sudah dikerjakan)

- Semua layar memakai API, tidak ada `DummyData`. `ApiClient` mengubah respons yang gagal di-parse jadi `ApiException`.
- `LessonDto.toLesson()` melewati step yang kind-nya tidak dikenal, isinya rusak, atau scene SPOT-nya tidak bisa digambar.
- **Bintang:** `LessonViewModel` menghitung `attempts`/`correctCount`/`hintsUsed`, mengirim `clientId` per permainan,
  lalu menampilkan layar hasil bintang. Aturan bintang dicerminkan di `data/Stars.kt`.
  LESSON: jawaban salah → tombol **COBA LAGI** (game di-reset). PRACTICE: hanya percobaan pertama yang dihitung, lalu lanjut.
- Peta level menampilkan bintang terbaik per level dan total per course. Home menampilkan total bintang dan Token Hakim.
- **Game interaktif** (digambar dengan Canvas, tanpa gambar dari server):
  - `SPOT` → `ui/screens/SpotQuizStep.kt`, scene `STREET` (dua gambar ditumpuk: A sesuai aturan, B melanggar).
    Petunjuk hanya lewat tombol "Minta petunjuk" (memakai petunjuk = maks. 2 bintang).
  - `DRAG` → `ui/screens/DragQuizStep.kt`, scene `CROSSING_STREET`, reaksi zona `SAFE_CROSS` / `CAR_HONK`.
    **Backend belum mengirim kind ini.**
- **Label unit:** header course dan kartu "Lanjutkan" di Home disusun app dari level aktif
  (`Course.progressLabel` = `BAB n · UNIT k/5` atau `BAB n · SELESAI`). `unitLabel` dan `currentUnitNumber` dari server
  diabaikan karena nilainya statis dan tidak mengikuti progres.
- Belum ada: jenjang, IMAGE/CASE, ujian, Mode Hakim, Leaderboard, Chat, offline.

---

## Addendum: yang menggantikan Planning PDF

| # | Topik | Planning PDF (usang) | Yang berlaku sekarang |
|---|---|---|---|
| A1 | Bagian 2 "Kondisi Saat Ini" | API tanpa bintang/token/SPOT | Lihat bagian **Kondisi saat ini** di atas |
| A2 | `POST …/complete` | `{correct, minutesSpent}` → `{course, progress}` | `{attempts \| correctCount, hintsUsed, minutesSpent, clientId}` → `{course, progress, stars, bestStars}` |
| A3 | Step kind | READ, EXAMPLES, QUIZ, + IMAGE, CASE | READ, EXAMPLES, QUIZ, **SPOT**, + IMAGE, CASE, **DRAG** (lihat A6) |
| A4 | `unitLabel` / `currentUnitNumber` | Tidak dibahas | Server: `unitLabel` diisi dari seed (`"BAB 1"`), `currentUnitNumber` = posisi level pertama yang belum selesai di `currentCourseId`. App tetap menyusun label sendiri |
| A5 | Bintang per unit | Tidak ada | Lihat tabel **Bintang per unitKind** di bawah |
| A6 | Game interaktif | Tidak ada | DRAG & SPOT boleh **menggantikan salah satu dari 3 soal** di unit 3 (QUIZ). Unit 3 tetap 3 tantangan |
| A7 | `maxStars` course | – | 3 × jumlah level yang bisa memberi bintang (unit 3 dan 5) = **6 per bab** |
| A8 | Mode Hakim | Tidak ada | Terbuka saat 5 level bab COMPLETED, artinya ujian sudah lulus (≥ 70). Setiap bab baru butuh 3 kasus Hakim |
| A9 | Ujian & offline | – | Ujian butuh koneksi (kunci jawaban hanya di server). Offline: tampilkan "Ujian butuh koneksi internet". `/sync` tidak menerima ujian |
| A10 | Gambar & offline | Coil memuat dari URL | Saat bundle `/content` diperbarui, prefetch semua `imageUrl` (IMAGE dan QUIZ) ke cache disk Coil |

### Bintang per unitKind

Aturan ini berlaku untuk level yang punya `unitKind`. Konten lama tanpa `unitKind` tetap memakai aturan LESSON/PRACTICE dari handover.

| Unit | type | Bintang |
|---|---|---|
| U1 INTRO, U2 ILLUSTRATED, U4 ADVANCED | LESSON | **0 bintang**. Cukup selesai (COMPLETED). Tidak ditampilkan bintang di node |
| U3 QUIZ (3 tantangan: QUIZ/SPOT/DRAG) | PRACTICE | Benar di percobaan pertama: 3/3 = 3, 2/3 = 2, 0–1 = 1. Memakai petunjuk = maks. 2 |
| U5 EXAM (10 soal, dinilai server) | PRACTICE | Dari skor **percobaan pertama yang lulus**: ≥ 90 = 3, ≥ 80 = 2, ≥ 70 = 1. Tetap setelah itu (tidak turun, tidak naik). Belum lulus = 0 |

`/complete` untuk U1/U2/U4 dikirim tanpa `attempts` (server memberi 0 bintang). `/complete` untuk EXAM tetap ditolak 400.
Respons `…/exam` menambah `stars` dan `bestStars`.

### Kontrak step DRAG (baru di backend)

```json
{ "kind": "DRAG", "modeLabel": "MODE MAIN", "title": "...", "mascotMessage": "...",
  "content": { "question": "Tarik Rina ke tempat aman!", "scene": "CROSSING_STREET",
    "item":  { "id": "rina", "label": "Rina", "startX": 0.2, "startY": 0.36 },
    "zones": [ { "id": "kiri",  "label": "", "x": 0.0, "y": 0.38, "w": 0.39, "h": 0.42, "correct": false, "reaction": "CAR_HONK" },
               { "id": "zebra", "label": "Zebra cross", "x": 0.4, "y": 0.38, "w": 0.2, "h": 0.42, "correct": true, "reaction": "SAFE_CROSS" } ],
    "feedbackCorrect": "...", "feedbackWrong": "..." } }
```

Koordinat adalah pecahan 0..1 dari scene; `startY` adalah posisi kaki tokoh. Tepat satu zona `correct: true`.
Scene yang dikenal app: `CROSSING_STREET`. Reaksi: `SAFE_CROSS`, `CAR_HONK`.

### Menambah scene baru (DRAG atau SPOT)

1. **App dulu:** gambar scene di Canvas dan daftarkan key-nya (`SpotScenes` untuk SPOT, konstanta scene/reaksi di
   `DragQuizStep.kt` untuk DRAG). Rilis app.
2. **Backend kemudian:** tambahkan key ke daftar yang diizinkan (`/admin/meta`) supaya admin bisa memakainya.
App versi lama yang menerima scene tidak dikenal akan melewati step itu.

---

## Prompt 0: Backend (jalankan di repo backend FastAPI, bukan repo app)

```
Baca docs/course-jenjang/PROMPT-claude.md bagian "Kondisi saat ini" dan "Addendum" lebih dulu, lalu
Planning-Fitur-Course-Jenjang.pdf bagian 3 (Database) dan 4 (Backend API), serta contoh data di
materi-seed.json (salin ketiga file itu ke repo ini dulu). Jika Addendum dan PDF berbeda, ikuti Addendum.
Backend ini sudah punya bintang, Token Hakim, Judge, leaderboard, SPOT, /content, /sync, dan admin website:
jangan rusak semua itu.

Implementasikan:
1. Migration: enum education_level (SD/SMP/SMA) dan unit_kind; kolom users.education_level (+ trigger
   immutable), courses.education_level/is_active/objectives/legal_basis, levels.unit_kind,
   tabel exam_attempts, kolom recorded_score/exam_passed/attempt_count di tabel progres level.
   Sesuaikan nama tabel dengan skema yang ADA di repo ini (planning memakai nama asumsi).
2. /auth/register wajib educationLevel (422 field "educationLevel" jika kosong/invalid);
   user di respons login/register dan GET /me menyertakan educationLevel;
   PUT /me/education-level hanya jika masih NULL, selain itu 409.
3. GET /courses, GET /content, dan /sync difilter jenjang user + is_active (409 field "educationLevel" jika user
   belum punya jenjang); akses course jenjang lain → 404. LevelNode menambah unitKind dan examScore.
   unitLabel course diisi dari seed ("BAB 1"); currentUnitNumber = posisi level pertama yang belum selesai.
4. Lesson: kind baru IMAGE {imageUrl,caption,alt}, CASE {story,analysis[],solution}, dan DRAG (kontrak di Addendum);
   READ menambah keyPoints; QUIZ menambah category, imageUrl, explanation.
   imagePath di DB diubah jadi imageUrl publik Supabase Storage (bucket lesson-illustrations).
   Untuk level EXAM, hapus "correct" dan "explanation" dari respons. Lesson menambah unitKind dan exam info.
   Validasi DRAG/SPOT: scene, spot, dan reaction harus ada di daftar /admin/meta; DRAG punya tepat 1 zona correct.
5. Bintang per unitKind sesuai tabel Addendum: U1/U2/U4 = 0, U3 aturan PRACTICE, U5 dari skor percobaan pertama
   yang lulus (≥90 = 3, ≥80 = 2, ≥70 = 1). maxStars = 3 x level yang bisa memberi bintang. Konten lama tanpa
   unitKind tetap memakai aturan lama.
6. POST /courses/{c}/levels/{l}/exam: penilaian di server, skor = benar x 10, KKM 70,
   recorded_score = percobaan pertama (tidak pernah ditimpa), level EXAM COMPLETED saat ada percobaan >= 70,
   bab berikutnya terbuka setelah itu. Bentuk respons seperti bagian 4.4 planning, ditambah stars dan bestStars.
   /complete menolak level EXAM (400). /sync menolak event untuk level EXAM (REJECTED, detail jelas).
7. Script seed idempoten scripts/seed_materi.py yang membaca materi-seed.json dan mengarsipkan course lama
   (is_active=false). Kasus Hakim untuk course baru dibuat terpisah (3 per bab); selama belum ada,
   judgeUnlocked tetap false.
8. Admin website: field jenjang di course, unitKind di level, editor step IMAGE (upload ke bucket), CASE, DRAG,
   dan kategori soal.
Tambahkan test untuk: penilaian ujian (attempt 1 = 60 lalu attempt 2 = 90 → recorded 60, passed true,
stars 3 karena percobaan pertama yang lulus = 90; attempt 3 = 100 tidak mengubah stars), immutability jenjang,
bintang per unitKind, validasi DRAG, dan filter jenjang di /content. Jangan ubah /chat, /leaderboard, dan /judge selain yang disebut.
Update OpenAPI schema (Pydantic models) supaya /docs mencerminkan kontrak baru, lalu jalankan scripts/smoke_test.py.
```

---

## Prompt 1: App, data layer

```
Konteks: repo Android Legaloo (Kotlin, Jetpack Compose). Baca docs/course-jenjang/PROMPT-claude.md bagian
"Kondisi saat ini" dan "Addendum", lalu Planning-Fitur-Course-Jenjang.pdf bagian 4 (kontrak API) dan 5.1
(daftar file), dan lihat bentuk data di materi-seed.json. Jika Addendum dan PDF berbeda, ikuti Addendum.

Kerjakan HANYA data layer:
- data/Models.kt: EducationLevel (SD/SMP/SMA + label "Sekolah Dasar" dst), UnitKind, field baru di LevelNode
  (unitKind, examScore), User.educationLevel (nullable), RegisterRequest.educationLevel, MeResponse,
  Lesson.unitKind + ExamInfo, StepContent.Read.keyPoints, StepContent.Image, StepContent.Case,
  Quiz.category/imageUrl/explanation, QuizOption.correct default false, ExamSubmitRequest, ExamResult (dengan
  stars dan bestStars), ExamReviewItem. Semua field baru wajib punya default supaya respons server lama tetap
  ter-parse. Jangan hapus field yang sudah ada (stars, tokens, Spot, Drag, progressLabel).
- data/Stars.kt: tambahkan aturan per unitKind dari Addendum (U1/U2/U4 = 0, U3 PRACTICE, U5 dari skor).
- data/remote/ApiClient.kt: tambah put() mengikuti pola post().
- data/LegalooRepository.kt: toLesson() mendukung kind "IMAGE" dan "CASE" (dengan runCatching seperti kind lain);
  submitExam(courseId, levelId, answers: List<Int?>, minutesSpent) yang meng-update _courses/_progress seperti
  completeLevel dan menyimpan lastExamResult (StateFlow).
- viewmodel/LessonViewModel.kt: level U1/U2/U4 mengirim /complete tanpa attempts dan tidak menampilkan layar bintang
  (cukup "Unit selesai!").
- data/AuthRepository.kt: register(..., educationLevel), setEducationLevel(), refreshMe().
- data/SessionStore.kt: simpan/baca education_level, needsEducationLevel, updateEducationLevel().
- viewmodel/AuthValidator.kt: educationLevel(value) → "Pilih jenjang pendidikanmu" jika null.
- Update test ApiParsingTest.kt, AuthValidatorTest.kt, LessonUiStateTest.kt untuk semua parsing/validasi baru
  (gunakan potongan JSON dari materi-seed.json; ingat konten EXAM dari server tidak punya "correct").
Jangan ubah file UI di langkah ini, kecuali perlu menambal pemanggilan register() supaya tetap compile
(isi sementara dengan TODO yang jelas). Jalankan ./gradlew test dan pastikan lulus.
```

## Prompt 2: App, pilih jenjang dan profil

```
Lanjutan fitur jenjang pendidikan (planning bagian 5.1–5.3). Data layer sudah ada.
- Buat ui/components/EducationLevelPicker.kt: 3 kartu pilihan (SD "Kelas 1–6", SMP "Kelas 7–9",
  SMA/SMK "Kelas 10–12"), state terpilih (border primary + ikon centang), pesan error di bawahnya,
  plus composable EducationLevelConfirmDialog dengan teks persis bagian 5.3 planning.
- RegisterViewModel/RegisterScreen: tambah picker di bawah password, teks peringatan
  "Jenjang tidak dapat diubah setelah akun dibuat.", DAFTAR → validasi → dialog → "Ya, buat akun" baru
  memanggil API. Error server field "educationLevel" tampil di picker.
- Buat EducationLevelViewModel + ui/screens/EducationLevelScreen.kt untuk user lama (tidak bisa dilewati;
  409 → refreshMe lalu lanjut ke Home).
- navigation: Routes.EDUCATION_LEVEL; enterApp di AppNavGraph dan start destination di MainActivity
  mengarah ke EDUCATION_LEVEL jika SessionStore.needsEducationLevel; CourseViewModel dan HomeViewModel
  menangani 409 field educationLevel dengan cara yang sama.
- ProfileScreen: kartu "JENJANG PENDIDIKAN" di bawah kartu AKUN (chip kode + nama lengkap + ikon gembok
  + "Dipilih saat pendaftaran dan tidak dapat diubah."). Jangan ubah bagian profil lain.
- CourseListScreen: subjudul "Materi jenjang {kode}".
Tambahkan @Preview untuk picker dan dialog. Build harus sukses.
```

## Prompt 3: App, isi unit (gambar, kasus, poin kunci)

```
Planning bagian 5.1 baris LessonScreen + 5.4, dan Addendum A10. Tambahkan dependency io.coil-kt:coil-compose:2.7.0
lewat gradle/libs.versions.toml dan app/build.gradle.kts.
Di ui/screens/LessonScreen.kt:
- StepView menangani StepContent.Image: AsyncImage rasio 3:2 dalam ContentCard, placeholder saat loading,
  kotak abu-abu + ikon + teks alt saat gagal, caption di bawah.
- StepContent.Case: kartu "Cerita kasus", daftar "Analisis" bernomor, kartu "Kesimpulan solusi" berlatar hijau lembut.
- Read.keyPoints: kartu "Poin kunci" di bawah paragraf.
- Quiz.imageUrl: gambar di atas pertanyaan; badge kategori (Dasar/Ilustrasi/Analisis);
  setelah PERIKSA di unit biasa tampilkan explanation.
Pertahankan ilustrasi Canvas CROSSING_* lama, SpotQuizStep, dan DragQuizStep. Jangan ubah alur ujian dulu (itu Prompt 4).
Tambahkan @Preview untuk Image (state error) dan Case.
```

## Prompt 4: App, mode ujian dan layar hasil

```
Planning bagian 4.4, 5.1 (LessonViewModel, ExamResultScreen, CourseContentScreen), 5.2-C, dan 6, ditambah
Addendum (bintang ujian, A7, A9).
- LessonViewModel: jika lesson.unitKind == EXAM → mode ujian: tidak ada PERIKSA, pilih lalu LANJUT,
  KEMBALI boleh mengganti jawaban, soal terakhir tombol "KUMPULKAN" dengan dialog konfirmasi
  (sebut jumlah soal yang belum dijawab), submit lewat LegalooRepository.submitExam, kunci tombol saat submit.
  Dialog "Keluar dari ujian? Jawabanmu tidak disimpan." saat menutup di tengah ujian.
  Tanpa koneksi: tampilkan "Ujian butuh koneksi internet" dan jangan mulai ujian.
- LessonScreen mode ujian: label "Ujian · Soal x/10", tanpa warna benar/salah, mascot netral.
- Buat ui/screens/ExamResultScreen.kt sesuai 5.2-C (lingkaran skor, status KKM 70, nilai tercatat
  percobaan pertama + catatan percobaan ke-n, bintang dari bestStars, review 10 soal yang bisa di-expand,
  tombol ULANGI UJIAN dan KEMBALI KE BAB / LANJUT KE BAB BERIKUTNYA). Data dari LegalooRepository.lastExamResult.
- Routes.EXAM_RESULT + AppNavGraph: setelah submit, ganti Lesson dengan ExamResult (popUpTo lesson inclusive).
- CourseContentScreen: ikon node per unitKind, badge skor di node EXAM jika examScore != null, bintang hanya di node
  unit 3 dan 5, snackbar locked "Raih nilai ≥ 70 di ujian bab sebelumnya" untuk level 1 bab yang terkunci.
  Header tetap memakai Course.progressLabel.
Unit 3 (QUIZ biasa) tetap memakai alur lama. Tambahkan unit test untuk logika state ujian
(jawaban tersimpan saat KEMBALI, hitung soal kosong). ./gradlew test harus lulus.
```

## Prompt 5: App + konten, game interaktif DRAG & SPOT

```
Baca PROMPT-claude.md bagian Addendum (A6, "Kontrak step DRAG", "Menambah scene baru"). Backend sudah mengirim DRAG.
- Pastikan DragQuizStep dan SpotQuizStep bekerja sebagai salah satu dari 3 tantangan unit 3 (PRACTICE):
  percobaan pertama dihitung ke correctCount, tidak ada COBA LAGI, petunjuk SPOT dihitung ke hintsUsed.
- Tambahkan ApiParsingTest untuk DRAG dari backend (termasuk zona tanpa label) dan untuk DRAG dengan scene
  tidak dikenal (harus dilewati). Tambahkan LessonUiStateTest untuk unit 3 campuran QUIZ + SPOT + DRAG.
- Buat docs/course-jenjang/SCENES.md: daftar scene, spot, reaksi, dan arti tiap key (untuk admin & penulis konten),
  serta usulan bab di materi-seed.json yang cocok diberi DRAG/SPOT (contoh: SD bab 3 dan SMP bab 6 lalu lintas).
Jangan ubah gambar scene yang sudah ada. ./gradlew test harus lulus.
```

## Prompt 6: App, Mode Hakim ("Jadi Hakim")

```
Ikuti kontrak Judge di backend (GET /courses/{id}/judge, POST /judge/{caseId}/answer) dan Addendum A8.
- Models + LegalooRepository: JudgeCase, JudgeAnswerRequest (verdict, mode FULL|VERDICT_ONLY, reasoning),
  JudgeAnswerResponse (stars, bestStars, verdictCorrect, graded, pointsCovered, points, feedback, note, tokensLeft, tokensMax).
- JudgeViewModel + ui/screens/JudgeScreen.kt: skenario → pilih 1 dari 4 putusan → nilai di app → tampilkan explanation
  → jika online dan token ada: "Kenapa?" (1–3 kalimat, maks. 500 karakter) → state "Hakim sedang menilai..." →
  feedback + poin kunci centang/silang. Token habis (403 field "tokens") atau offline → Mode Offline (VERDICT_ONLY).
  graded=false → tampilkan note.
- CourseContentScreen: node/kartu "Jadi Hakim" di akhir peta saat judgeUnlocked, dengan judgeStars/judgeMaxStars.
- Update tokensLeft di progress dari respons. Unit test parsing + state. ./gradlew test harus lulus.
```

## Prompt 7: App, Leaderboard

```
GET /leaderboard → {entries:[{rank, displayName, totalStars, isMe}], me:{rank|null, displayName, totalStars}}.
- LeaderboardViewModel + ui/screens/LeaderboardScreen.kt: daftar top 20, baris "Kamu" disorot, posisi saya di bawah
  jika di luar 20, "Kumpulkan bintang pertamamu!" jika me.rank null.
- Simpan respons terakhir (SharedPreferences/JSON) dan tampilkan "Terakhir diperbarui ..." saat offline.
- Akses dari Home (kartu BINTANG) dan/atau bottom bar. Unit test parsing. Build harus sukses.
```

## Prompt 8: App, Tanya Legaloo (chat)

```
POST /chat body {"query": "...", "voice_mode": false} (snake_case!), respons text/plain streaming tanpa auth.
- data/ChatRepository.kt: baca body bertahap dengan OkHttp response.body!!.source() (jangan .string()),
  emit potongan teks lewat Flow<String>. Read timeout cukup panjang untuk stream.
- ChatViewModel + ui/screens/ChatScreen.kt menggantikan PlaceholderScreen("Tanya Legaloo"): gelembung chat,
  indikator mengetik sampai byte pertama datang, teks ditambah saat mengalir, tampilkan apa adanya (tanpa markdown).
  Tidak ada error JSON di endpoint ini; IOException → pesan koneksi.
Unit test untuk penggabungan potongan stream. Build harus sukses.
```

## Prompt 9: App, offline-first (/content + /sync)

```
Ikuti bagian "Kondisi saat ini" (Offline) dan Addendum A9–A10; detail skema GET /content dan POST /sync ada di
https://legaloo-backend.vercel.app/docs.
- Tambahkan Room: tabel bundle konten (JSON + version), cache courses/progress terakhir, dan antrean event
  (LEVEL_COMPLETE, JUDGE_VERDICT) dengan clientId + playedAt (ISO dengan offset, mis. 2026-12-02T09:15:00+07:00).
- LegalooRepository: refresh /content saat app start dan setelah login dengan If-None-Match (304 = pakai cache);
  prefetch semua imageUrl ke cache Coil. Lesson dibaca dari bundle jika offline. Lock state offline = cache /courses
  + event yang belum terkirim (level terbuka jika level sebelumnya selesai).
- Selesai level/putusan Hakim saat offline (atau saat request gagal): masukkan ke antrean, tampilkan bintang dari
  data/Stars.kt. Saat online: POST /sync (maks. 100), hapus APPLIED/DUPLICATE/REJECTED, ganti cache dengan
  courses/progress dari respons. Gunakan WorkManager dengan constraint jaringan.
- Ujian tetap online-only (A9).
Unit test untuk antrean dan penggabungan lock state. ./gradlew test harus lulus.
```

## Prompt 10: Verifikasi akhir

```
Jalankan checklist pengujian di Planning bagian 8 sejauh bisa diuji dari app/emulator dan unit test, ditambah:
- Bintang: U1/U2/U4 tanpa bintang; U3 3/3 = 3 bintang, memakai petunjuk = maks. 2; ujian lulus 90 di percobaan
  pertama yang lulus = 3 bintang; maxStars per bab = 6.
- Header course menampilkan "BAB n · UNIT k/5" sesuai level aktif dan "SELESAI" setelah ujian lulus.
- DRAG dan SPOT bisa dimainkan; scene tidak dikenal dilewati tanpa crash.
- Mode Hakim terbuka setelah ujian lulus; token berkurang 1 per jawaban FULL; Mode Offline jalan.
- Leaderboard menampilkan posisi saya; offline menampilkan salinan terakhir.
- Chat mengalir bertahap.
- Mode pesawat: lesson dari bundle, hasil masuk antrean, sinkron saat online; ujian menolak dengan pesan.
Laporkan item mana yang lulus, gagal (dengan detail), dan yang tidak bisa diuji (mis. butuh backend/gambar).
Jangan memperbaiki apa pun tanpa saya setujui dulu.
```

---

### Tips

- Kalau backend belum siap, tambahkan kalimat ini ke Prompt 3 atau 4:
  "buat FakeLessonSource sementara di debug yang membaca materi-seed.json dari assets, jangan dipakai di release".
- Ilustrasi PNG ada di folder `ilustrasi/`. Upload isinya ke bucket `lesson-illustrations` dengan struktur folder yang sama.
  Path file sudah dicocokkan dengan field `imagePath` di `materi-seed.json`.
- Akun demo backend di-reset setiap pagi hari demo (`db/seed.sql`). Akun yang didaftarkan saat uji coba tetap ada.
- Prompt 6–9 tidak bergantung pada jenjang dan bisa dikerjakan sebelum Prompt 0 selesai di backend.
