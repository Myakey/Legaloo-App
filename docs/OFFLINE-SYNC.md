# Offline-first and sync in Legaloo

**In one line:** Room is the app's single source of truth. The network only fills Room and empties the queue; every
screen reads from Room, so the app looks and works the same with or without internet.

## Data flow

```
Compose screen  <-  ViewModel (StateFlow)  <-  Repository  <-  Room (Flow)   <-- the UI only reads here
                                                   |
                       network (FastAPI on Vercel) +-> writes into Room / drains the queue
```

| Data | Where the screen reads it |
|---|---|
| Course map | Room `cache["courses"]` with the unsynced results laid over it (`mergeOffline`) |
| Streak, daily target, stars, tokens | Room `cache["progress"]` |
| Lesson content | The `/content` bundle in Room (checked once per session with its ETag). Exams come from the server. |
| Coins, borders, bio | The last server copy on the phone, with queued profile changes laid over it (`withEdits`) |
| Offline queue | Room `pending_event` |

Code: `data/LegalooRepository.kt`, `data/local/LocalStore.kt`, `data/Offline.kt`, `data/SyncWorker.kt`, `data/SyncStatus.kt`.

## What works offline

| Feature | Offline? | How |
|---|---|---|
| Home, course list, chapter map | Yes | Read from Room |
| Lessons, quizzes, practice (DRAG/SPOT) | Yes | Played from the bundle; the result is queued (`LEVEL_COMPLETE`) |
| Judge Mode, verdict only | Yes | Graded on the phone (max 1 star), queued (`JUDGE_VERDICT`) |
| Edit bio, put on / take off a border | Yes | Shown at once, queued (`PROFILE_UPDATE`) |
| Profile photo, study reminders, theme | Yes | Stored only on the phone |
| Leaderboard | Last copy | Shown with its time; refreshed online |
| Chapter exam | No, on purpose | The answer key is only on the server (no cheating) |
| Judge Mode with reasoning | No, on purpose | Graded by AI on the server |
| Buying a border | No, on purpose | Coins are counted by the server |
| Tanya Legaloo (chat) | No, on purpose | The AI runs on the server |
| Delete account | No, on purpose | The server must check the password; never queued |

## The queue (`pending_event`)

| Column | Meaning |
|---|---|
| `clientId` (primary key) | A UUID made when the level is played; for profile changes `profile:<field>:<account>` |
| `type` | `LEVEL_COMPLETE`, `JUDGE_VERDICT` or `PROFILE_UPDATE` |
| `json` | The exact body that will be sent |
| `playedAt` | When it was played, with the phone's UTC offset (e.g. `2026-12-02T09:15:00+07:00`) |
| `ownerId` | The account it belongs to |

## When sync runs (no button)

1. **WorkManager** unique work `legaloo-sync`: needs a network, retries with exponential backoff (30 s), survives the
   app being closed or the phone restarting. It is scheduled every time something is queued.
2. **Connectivity watcher**: when the phone comes back online with items waiting, it schedules the sync again.
3. Opening **Home** or **Profile** also sends the queue first.

Only one sync runs at a time (a `Mutex`), so the worker and Home never send the same items at once.

## Conflict strategy

1. **The server decides.** Stars and coins shown offline are a preview made with the same rules as the server. After a
   sync the server's courses, progress and coin balance replace the phone's copies.
2. **Sending twice is safe.** Every play has its own `clientId`. The server answers each one with `APPLIED`,
   `DUPLICATE` (already counted) or `REJECTED`. A retry, a crash after sending, or two syncs can't count a play twice.
3. **Best stars are kept.** Replaying a level never lowers its stars, offline (the map overlay takes the max) or on the
   server.
4. **Order is kept.** Items are sent oldest first by `playedAt`, and the server applies them in that order, so streaks,
   daily minutes (counted on the WIB day of `playedAt`) and level unlocks come out the same as if played online.
5. **Profile changes: last write wins, per field.** There is one queue slot per field (bio, border), so a newer change
   replaces an older one. A change saved online directly removes an older queued one, so it can't overwrite it later.
   A change made while the previous one is being sent stays queued (`removeIfUnchanged`).
6. **Refused items are reported, not hidden.** A `REJECTED` item leaves the queue, the server's copy is shown again,
   and Home shows a notice ("… ditolak server: <reason>") until the student taps **Mengerti**.

## No data loss

- **Logout while offline** keeps the queue. Rows carry their `ownerId` and are sent the next time that account logs
  in. Another account on the same phone never sees or sends them.
- **App updates** never wipe the queue: every Room schema change bumps the version and ships a `Migration`
  (v1 → v2 added `ownerId`). Schemas are exported to `app/schemas/` (commit them). The database is only rebuilt from
  empty on a *downgrade* (installing an older build over a newer one).
- **"Offline" and "the server's answer can't be read" are different errors** (`ApiException.OFFLINE` = 0,
  `ApiException.UNREADABLE` = -1). Only offline is queued; a parsing bug shows an error instead of hiding in the queue.
- **Deleting the account** throws its queue away on purpose (the account no longer exists).

## Sync status (shown on Home and Kursus)

| Chip | Meaning |
|---|---|
| Tersinkron | Online, nothing waiting |
| Menyinkronkan N hasil… | Sending now |
| N menunggu sinkron | Online, waiting for the worker's next try |
| Offline · N belum terkirim | No connection; N items are safe in Room |

## Demo script (offline → online)

1. Online: Home shows **Tersinkron**. Open App Inspection → Database Inspector → `pending_event` (empty).
2. Turn on airplane mode. The chip changes to **Offline**. Close and reopen the app: everything is still there.
3. Play a level to the end and change the bio. The chip shows **Offline · 2 belum terkirim**; two rows appear in
   `pending_event`; the map shows the level completed.
4. Try the chapter exam: "Ujian butuh koneksi internet" (by design, see the table above).
5. Turn the internet back on and touch nothing. The chip goes **Menyinkronkan…** → **Tersinkron**; `pending_event` is
   empty; the stars and the bio are on the server (check Supabase: the result is there once).
