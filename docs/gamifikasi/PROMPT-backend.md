# Prompt Claude (backend): Koin, Toko Bingkai, Biodata & Level Praktik

Prompt ini untuk tim backend (`legaloo-backend.vercel.app`). Tempel ke Claude Code di repo backend, **satu bagian per
sesi** sesuai urutan. Setelah tiap bagian: review diff, jalankan tes, deploy ke staging, lalu commit.

Versi 1 · 4 Desember 2026. Sumber kebenaran untuk aturan di bawah adalah app Android saat ini:
`data/Gamification.kt`, `data/GamificationApi.kt`, `data/LocalLevels.kt` (repo `Legaloo-App`).

## Kondisi saat ini

- App sudah punya koin, toko bingkai, biodata, dan level praktik SD bab 1, tetapi **semuanya disimpan di HP**
  (SharedPreferences per akun). Ganti HP atau hapus data app = koin hilang.
- Pengingat belajar (notifikasi) sudah berjalan penuh di HP dan **tidak butuh backend**.
- Tugas backend: jadikan server sumber kebenaran untuk koin, bingkai, biodata, dan level praktik.

## Aturan umum

- Ikuti gaya kode dan pola error yang sudah ada (`{detail, field}`), dan zona waktu **WIB** untuk semua hitungan hari.
- Jangan ubah perilaku endpoint lama. Field baru di respons selalu **opsional** bagi app lama.
- Semua perubahan koin harus **atomik** (transaksi DB) dan **idempoten**.
- Tulis tes untuk setiap aturan di bawah.

---

## Bagian 1 · Skema database

Buat migrasi:

```sql
-- Dompet: satu baris per user, dibuat otomatis saat pertama dibutuhkan.
create table user_wallet (
  user_id          uuid primary key references users(id) on delete cascade,
  coins            integer not null default 0 check (coins >= 0),
  equipped_border  text null references border_catalog(id),
  bio              varchar(120) not null default '',
  updated_at       timestamptz not null default now()
);

create table border_catalog (
  id      text primary key,          -- dipakai app sebagai key, jangan diganti
  name    text not null,
  price   integer not null check (price > 0),
  tier    text not null check (tier in ('SIMPLE','GRADIENT','PATTERN')),
  style   jsonb not null,            -- warna untuk app (lihat seed)
  active  boolean not null default true,
  sort    integer not null default 0
);

create table user_borders (
  user_id    uuid references users(id) on delete cascade,
  border_id  text references border_catalog(id),
  bought_at  timestamptz not null default now(),
  price_paid integer not null,
  primary key (user_id, border_id)
);

-- Bintang yang sudah dibayar koin, per sumber. Mencegah bayar dua kali.
create table star_payouts (
  user_id     uuid references users(id) on delete cascade,
  source      text not null,          -- 'level:<levelId>' atau 'judge:<caseId>'
  paid_stars  integer not null check (paid_stars between 0 and 3),
  updated_at  timestamptz not null default now(),
  primary key (user_id, source)
);

-- Riwayat (untuk audit dan debugging).
create table coin_ledger (
  id          bigserial primary key,
  user_id     uuid references users(id) on delete cascade,
  delta       integer not null,       -- + dapat, - beli
  reason      text not null,          -- 'STARS' | 'BUY_BORDER' | 'MIGRATION'
  source      text null,              -- 'level:12', 'border:solid_blue', ...
  multiplier  numeric(3,1) null,
  created_at  timestamptz not null default now()
);
```

Seed `border_catalog` (harga dan id **harus sama** dengan app):

| id | name | price | tier | style |
|---|---|---|---|---|
| `solid_blue` | Biru Legaloo | 100 | SIMPLE | `{"type":"solid","color":"#1F4FA3"}` |
| `solid_red` | Merah Semangat | 150 | SIMPLE | `{"type":"solid","color":"#D93A3A"}` |
| `solid_green` | Hijau Daun | 200 | SIMPLE | `{"type":"solid","color":"#2E9E5B"}` |
| `gradient_sunset` | Senja | 350 | GRADIENT | `{"type":"gradient","colors":["#FAB826","#F0629B","#7B4FB8","#FAB826"]}` |
| `gradient_rainbow` | Pelangi | 450 | GRADIENT | `{"type":"gradient","colors":["#D93A3A","#FAB826","#2E9E5B","#1F9BD9","#7B4FB8","#D93A3A"]}` |
| `pattern_stars` | Malam Berbintang | 500 | PATTERN | `{"type":"stars","base":"#1B2A4E","accent":"#3A5BA8","star":"#FAB826"}` |

Tes: migrasi naik/turun, seed tepat 6 baris, `coins` tidak bisa negatif.

---

## Bagian 2 · Aturan koin

Buat satu modul (misalnya `coins.ts` / `coins.py`) dengan fungsi murni:

```
COINS_PER_STAR = 10
WEEKLY_STREAK_MAX = 5

weeklyStreak(streakCount, todayWIB) = min(streakCount, isoDayOfWeek(todayWIB) /* Senin = 1 */, 5)
multiplier(weekly) = 2.0 jika weekly >= 5; 1.5 jika weekly >= 3; selain itu 1.0
coinsFor(previousBest, newBest, weekly) = round(max(0, newBest - previousBest) * 10 * multiplier(weekly))
```

- `streakCount` adalah streak yang **sudah ada** di `/me/progress` (jangan diganti). Streak mingguan hanya dihitung
  sejak Senin WIB, jadi reset tiap Senin dan maksimal 5 hari.
- Pakai streak **setelah** permainan ini dicatat (permainan hari ini ikut menambah streak).
- Pembulatan: half-up (1 bintang × 1,5 = 15 koin; tidak ada pecahan karena 10 × 1,5 bulat).

Fungsi bayar (dalam transaksi yang sama dengan penyimpanan bintang):

```
payStars(userId, source, previousBest, newBest, streakCount):
  paid = star_payouts[userId, source] ?? 0
  baseline = max(previousBest, paid)
  if newBest <= baseline: return { coinsEarned: 0 }
  coins = coinsFor(baseline, newBest, weeklyStreak(streakCount, todayWIB))
  upsert star_payouts(userId, source, newBest)
  wallet.coins += coins
  insert coin_ledger(+coins, 'STARS', source, multiplier)
  return { coinsEarned: coins, coinMultiplier, coinsBalance: wallet.coins }
```

Tes wajib (sama persis dengan `GamificationTest.kt` di app):

| Kasus | Hasil |
|---|---|
| streak 12, hari Senin | weekly 1 |
| streak 12, hari Rabu | weekly 3 |
| streak 12, hari Minggu | weekly 5 |
| streak 2, hari Jumat | weekly 2 |
| 0 → 3 bintang, weekly 1 | 30 koin |
| 2 → 3 bintang, weekly 0 | 10 koin |
| 3 → 3 bintang | 0 koin |
| 0 → 1 bintang, weekly 3 | 15 koin |
| 0 → 3 bintang, weekly 5 | 60 koin |
| hasil yang sama dikirim dua kali (clientId sama / sync ulang) | dibayar sekali |

---

## Bagian 3 · Bayar koin di endpoint bintang

Panggil `payStars` di:

1. `POST /courses/{id}/levels/{levelId}/complete` → source `level:{levelId}`, previousBest = bintang terbaik sebelum
   permainan ini, newBest = bintang terbaik sesudahnya.
2. `POST /courses/{id}/levels/{levelId}/exam` → source `level:{levelId}`, pakai `bestStars` ujian.
3. `POST /judge/{caseId}/answer` → source `judge:{caseId}`.
4. `POST /sync` untuk event `LEVEL_COMPLETE` dan `JUDGE_VERDICT` (idempoten lewat `clientId`, seperti sekarang).

Tambahkan ke **setiap** respons di atas (opsional bagi app lama):

```json
{ "coinsEarned": 30, "coinMultiplier": 1.5, "coinsBalance": 480 }
```

Untuk `/sync`, tambahkan `coinsBalance` di root respons dan `coinsEarned` per hasil event.

Material unit (INTRO, ILLUSTRATED, ADVANCED) memberi 0 bintang, jadi 0 koin.

---

## Bagian 4 · Endpoint dompet, toko, dan profil

### `GET /me/wallet`

```json
{
  "coins": 480,
  "ownedBorders": ["solid_blue", "gradient_sunset"],
  "equippedBorder": "gradient_sunset",
  "bio": "Kelas 5, ingin jadi hakim!",
  "weeklyStreak": 3,
  "coinMultiplier": 1.5
}
```

Buat baris `user_wallet` otomatis kalau belum ada.

### `GET /store/borders`

```json
[{ "id": "solid_blue", "name": "Biru Legaloo", "price": 100, "tier": "SIMPLE", "style": {...}, "owned": true }]
```

Hanya `active = true`, urut `sort` lalu `price`.

### `POST /store/borders/{id}/buy`

- Dalam satu transaksi dengan `SELECT ... FOR UPDATE` pada `user_wallet`:
  - border tidak ada / tidak aktif → `404 {detail, field: "border"}`
  - sudah dimiliki → `409 {detail: "Kamu sudah punya bingkai ini.", field: "owned"}`
  - koin kurang → `409 {detail: "Koinmu kurang N.", field: "coins"}`
  - sukses → kurangi koin, insert `user_borders` + `coin_ledger(-price, 'BUY_BORDER')`.
- Respons sukses: objek dompet seperti `GET /me/wallet`.
- Tes: dua request beli bersamaan dengan koin pas untuk satu → hanya satu yang berhasil.

### `PATCH /me/profile`

Body (semua opsional): `{ "bio": "...", "equippedBorder": "solid_blue", "clearBorder": true }`

- `bio`: trim, maks. 120 karakter (422 kalau lebih), boleh kosong. Saring kata kasar kalau sudah ada filternya.
- `equippedBorder` harus dimiliki (403 `field: "equippedBorder"` kalau belum). `clearBorder: true` melepas bingkai.
- Respons: objek dompet.

Admin (`/admin-ui`): halaman daftar bingkai (ubah nama, harga, aktif) dan lihat `coin_ledger` per user.

---

## Bagian 5 · Level praktik SD bab 1 (DRAG)

Saat ini app **menambahkan sendiri** level ini ke peta (id negatif, `-1000 - courseId`). Pindahkan ke database:

1. Tambah nilai enum `unitKind` baru: **`PRACTICE`** (nama di app: "Praktik"). Aturannya:
   - memberi bintang dengan aturan PRACTICE (3/3 benar di percobaan pertama = 3, 2/3 = 2, 0–1 = 1, petunjuk maks. 2);
   - body `/complete` sama seperti unit QUIZ (`correctCount`, `hintsUsed`).
2. Tambah scene DRAG **`CLASSROOM`** dan reaksi **`DROP_IN`** dan **`MESSY`** ke validasi step DRAG dan ke
   `GET /admin/meta`. Scene lama (`CROSSING_STREET`, `SAFE_CROSS`, `CAR_HONK`) tetap.
   - `CLASSROOM`: rak buku kiri (`x 0.02 w 0.25 y 0.18 h 0.6`), jendela (`x 0.37 w 0.26 y 0.06 h 0.34`), kolong meja
     (`x 0.35 w 0.3 y 0.62 h 0.2`), tempat sampah (`x 0.74 w 0.24 y 0.5 h 0.4`).
   - `item.id` menentukan gambar: `trash` (bungkus jajan), `book` (buku), lainnya tokoh anak.
3. Seed level **"Ayo Praktik Aturan!"** di SD bab 1 ("Mengenal Aturan dan Hukum"), **tepat sebelum unit EXAM**
   (geser `position` ujian +1). Isi step ada di `docs/gamifikasi/level-praktik-sd-bab1.json` (format sama dengan
   `materi-seed.json`).
4. Ujian bab itu baru terbuka (`ACTIVE`) setelah level praktik `COMPLETED`. `Course.maxStars` bab itu menjadi 9.
5. `/content` bundle ikut berisi level ini, supaya bisa dimainkan offline.
6. Setelah deploy: kabari tim app untuk menghapus `LocalLevels.kt` (app sudah bisa memainkan dan menggambar level ini
   dari data server).

Tes: urutan level SD bab 1 = INTRO, ILLUSTRATED, QUIZ, ADVANCED, PRACTICE, EXAM; ujian `LOCKED` sebelum praktik
selesai; step DRAG dengan scene/reaksi di luar daftar ditolak validasi admin.

---

## Bagian 6 · Migrasi data dari HP

User yang sudah bermain menyimpan koin dan bingkai di HP. Jangan percaya angka koin dari app (bisa diubah). Pilihan
yang disarankan:

- **Sekali saja per user**, saat `user_wallet` dibuat: `coins = 10 × (jumlah bintang terbaik semua level + kasus Hakim)`
  tanpa multiplier, isi `star_payouts` dengan bintang terbaik saat ini, dan catat `coin_ledger(reason: 'MIGRATION')`.
- Bingkai yang dibeli di HP **tidak** dipindahkan otomatis (koin hasil migrasi bisa dipakai membeli ulang).
- Endpoint opsional `POST /me/wallet/import {bio}` hanya untuk memindahkan **biodata** dari HP (sekali, kalau bio
  server masih kosong).

Putuskan dengan tim app sebelum deploy, lalu tulis di changelog.

---

## Definition of done

- [ ] Migrasi + seed jalan di staging, tes lulus.
- [ ] `complete`, `exam`, `judge`, `sync` mengembalikan `coinsEarned/coinMultiplier/coinsBalance`.
- [ ] `GET /me/wallet`, `GET /store/borders`, `POST /store/borders/{id}/buy`, `PATCH /me/profile` terdokumentasi di `/docs`.
- [ ] Level praktik SD bab 1 tampil di `/courses` dan `/content`, ujian terkunci sampai praktik selesai.
- [ ] Kabari tim app: set `GamificationApi.ENABLED = true`, sambungkan `CoinWallet` ke endpoint, hapus `LocalLevels.kt`.
