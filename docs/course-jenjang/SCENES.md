# Scene game DRAG & SPOT

Untuk admin dan penulis konten. Daftar ini mengikuti app versi saat ini (`data/Stars.kt`: `DragScenes`, `SpotScenes`).
Gambar scene dibuat oleh app dengan Canvas, jadi admin hanya memilih **key**. Step dengan scene, spot, atau reaksi yang
tidak dikenal **dilewati** oleh app (tidak crash, tapi soalnya hilang). Jadi pakai hanya key di bawah ini, dan pastikan
key yang sama juga ada di `GET /admin/meta`.

## Aturan umum

- DRAG dan SPOT dipakai di **unit 3 (QUIZ)** dan menggantikan **salah satu** dari 3 soal. Unit 3 tetap 3 tantangan.
- Bintang unit 3: hanya percobaan pertama setiap tantangan yang dihitung (3/3 = 3 bintang, 2/3 = 2, 0–1 = 1).
  Tidak ada tombol COBA LAGI: setelah game selesai, anak lanjut ke tantangan berikutnya.
- SPOT: memakai tombol "Minta petunjuk" membatasi level itu maks. 2 bintang.
- Teks (`question`, `label`, `explanation`, `feedbackCorrect`, `feedbackWrong`) ditulis bebas dalam Bahasa Indonesia,
  sesuai jenjang.

## DRAG: tarik tokoh ke tempat yang benar

Kontrak lengkap ada di `PROMPT-claude.md`, bagian "Kontrak step DRAG". Ringkasnya:

- `item`: tokoh yang ditarik. `startX`, `startY` adalah posisi **kaki** tokoh, pecahan 0..1 dari lebar/tinggi scene.
- `zones`: area tempat tokoh bisa dilepas (`x`, `y`, `w`, `h` pecahan 0..1). **Tepat satu** zona `correct: true`,
  minimal 2 zona. `label` boleh kosong (tidak ditampilkan).
- `reaction` per zona menentukan animasi setelah tokoh dilepas di sana. Boleh kosong (tanpa animasi khusus).

### Scene

| Key | Gambar | Zona yang cocok |
|---|---|---|
| `CROSSING_STREET` | Jalan raya dengan trotoar di atas dan bawah, lampu pejalan kaki, dan zebra cross di tengah (x 40–60%). Tokoh mulai di trotoar atas. | Kiri jalan `x 0.0 w 0.39`, zebra cross `x 0.4 w 0.2`, kanan jalan `x 0.61 w 0.39`, semua `y 0.38 h 0.42` |

### Reaksi

| Key | Arti | Pakai untuk |
|---|---|---|
| `SAFE_CROSS` | Lampu pejalan kaki jadi hijau, tokoh berjalan menyeberang, lalu konfeti dan lencana "aman". | Zona yang benar (zebra cross) |
| `CAR_HONK` | Mobil datang, mengerem, dan membunyikan klakson; tokoh kaget dan lari kembali ke trotoar. | Zona yang berbahaya (jalan di luar zebra cross) |

Catatan: di app saat ini, zona `correct: true` selalu memutar animasi menyeberang, apa pun reaksinya. Zona salah tanpa
reaksi (atau dengan reaksi selain `CAR_HONK`) memutar reaksi umum: layar berkedip merah dan tokoh kembali ke awal.

## SPOT: cari perbedaan

Dua gambar scene yang sama: gambar A sesuai aturan, gambar B melanggar di setiap spot yang dipilih admin.
Anak mengetuk pelanggaran di gambar B.

- `differences`: 1–5 spot dari daftar scene, masing-masing dengan `label` (nama pelanggaran) dan `explanation`
  (aturan di baliknya, tampil setelah ditemukan).
- `maxMistakes`: jumlah ketukan salah yang diizinkan (default 3). Lebih dari itu, game selesai dan dihitung salah.

### Scene `STREET`

Jalan dengan lampu pejalan kaki, zebra cross, pejalan kaki, dan sepeda motor berboncengan (pengendara dan penumpang).

| Spot | Gambar A (benar) | Gambar B (melanggar) | Contoh `explanation` |
|---|---|---|---|
| `PEDESTRIAN_LIGHT` | Lampu pejalan kaki hijau | Lampu merah, anak tetap menyeberang | Menyeberang hanya saat lampu pejalan kaki hijau. |
| `ZEBRA_CROSS` | Orang dewasa menunggu di trotoar | Orang dewasa menyeberang di tengah jalan, bukan di zebra cross | Menyeberang di zebra cross atau jembatan penyeberangan. |
| `RIDER_HELMET` | Pengendara motor memakai helm | Pengendara tanpa helm | Pengendara sepeda motor wajib memakai helm SNI (UU No. 22 Tahun 2009). |
| `PASSENGER_HELMET` | Penumpang memakai helm | Penumpang tanpa helm | Penumpang sepeda motor juga wajib memakai helm SNI. |
| `UNDERAGE_RIDER` | Pengendara dewasa | Pengendara masih anak-anak (di bawah umur) | SIM C baru bisa dimiliki pada usia 17 tahun. |
| `PHONE_CROSSING` | Pejalan kaki di zebra cross melihat ke depan | Pejalan kaki menyeberang sambil main HP | Saat menyeberang, lihat kiri dan kanan, bukan layar HP. |

## Usulan bab di materi-seed.json

Di seed, unit 3 setiap bab masih 3 soal QUIZ: soal 1–2 kategori BASIC, soal 3 ILLUSTRATION. Game paling cocok
menggantikan **soal 3** (soal bergambar), karena isinya sudah tentang situasi yang bisa digambar, dan soal 1–2 tetap
menguji hafalan dasar.

| Jenjang & bab | Soal yang diganti | Game | Isi yang diusulkan |
|---|---|---|---|
| SD bab 3 "Tertib Berlalu Lintas" | Soal 3 ("Apa yang kurang tepat pada gambar?") | DRAG `CROSSING_STREET` | "Seberangkan Rina": tarik Rina ke zebra cross (`SAFE_CROSS`); kiri/kanan jalan `CAR_HONK`. Sesuai soal 2 tentang tempat paling aman menyeberang. Sudah dipakai di naskah demo. |
| SMP bab 6 "Lalu Lintas dan Tanggung Jawab Remaja" | Soal 3 ("Berapa jenis pelanggaran yang terlihat pada gambar?") | SPOT `STREET` | Spot `UNDERAGE_RIDER`, `RIDER_HELMET`, `PASSENGER_HELMET`, `PHONE_CROSSING`. Cocok dengan soal 1 (usia SIM C) dan soal 2 (helm SNI). |
| SD bab 1 "Mengenal Aturan dan Hukum" (opsional) | Soal 3 | SPOT `STREET` | 2 spot saja (`PEDESTRIAN_LIGHT`, `ZEBRA_CROSS`) sebagai contoh "aturan di jalan", sesuai ilustrasi unit 2 bab ini (rumah, sekolah, jalan). |

Bab lain (perundungan, internet, HAM, hukum pidana/perdata, dan seterusnya) belum punya scene yang cocok; tetap QUIZ.
Ide scene berikutnya, setelah app menggambarnya dan backend mengizinkannya (lihat "Menambah scene baru" di
`PROMPT-claude.md`):

- SPOT `CLASSROOM` (perundungan: mengejek, mengucilkan, merusak barang teman) untuk SD bab 4 dan SMP bab 4.
- SPOT `PHONE_SCREEN` (data pribadi di unggahan, tautan mencurigakan) untuk SD bab 5, SMP bab 5, dan SMA bab 7.
- DRAG `SORT_ALLOWED` (pilah ke "Boleh" / "Tidak boleh") untuk bab norma dan hak & kewajiban.
