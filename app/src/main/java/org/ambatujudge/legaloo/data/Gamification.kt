package org.ambatujudge.legaloo.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import org.ambatujudge.legaloo.data.remote.ApiClient
import org.ambatujudge.legaloo.data.remote.ApiException
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** Days count in WIB, the same zone the backend uses for streaks and Token Hakim. */
val WIB: ZoneId = ZoneId.of("Asia/Jakarta")

fun todayWib(): LocalDate = LocalDate.now(WIB)

/**
 * Coin rules. 1 star = [COINS_PER_STAR] coins, and only the stars above the level's previous best pay
 * (replaying a level for the same stars pays nothing).
 *
 * The weekly streak multiplies the coins: from day 3 of the week ×1.5, on day 5 ×2.
 * The weekly streak is the existing `streakCount` from `/me/progress`, counted only from this Monday (WIB),
 * so it resets every Monday and tops out at [WEEKLY_STREAK_MAX] days.
 */
object CoinRules {
    const val COINS_PER_STAR = 10
    const val WEEKLY_STREAK_MAX = 5

    /** The streak inside this week: never more than the days since Monday (Monday = 1), at most 5. */
    fun weeklyStreak(streakCount: Int, today: LocalDate = todayWib()): Int =
        minOf(streakCount.coerceAtLeast(0), today.dayOfWeek.value, WEEKLY_STREAK_MAX)

    /** ×2 at 5 days, ×1.5 from 3 days, otherwise ×1. */
    fun multiplier(weeklyStreak: Int): Double = when {
        weeklyStreak >= 5 -> 2.0
        weeklyStreak >= 3 -> 1.5
        else -> 1.0
    }

    /** Coins for going from [previousBest] to [newBest] stars. Rounded to whole coins. */
    fun coinsFor(previousBest: Int, newBest: Int, weeklyStreak: Int): Int {
        val newStars = (newBest - previousBest).coerceAtLeast(0)
        return (newStars * COINS_PER_STAR * multiplier(weeklyStreak)).roundToInt()
    }

    /** "×1,5" for the UI. */
    fun multiplierLabel(multiplier: Double): String =
        if (multiplier % 1.0 == 0.0) "×${multiplier.toInt()}" else "×" + multiplier.toString().replace('.', ',')
}

// ---------------- Avatar borders ----------------

/** How a border is drawn. Colors are ARGB longs so the data layer doesn't need Compose. */
@Serializable
sealed interface BorderStyle {
    @Serializable data class Solid(val color: Long) : BorderStyle
    @Serializable data class Gradient(val colors: List<Long>) : BorderStyle
    /** A ring in [base] with little stars in [star] around it. */
    @Serializable data class StarPattern(val base: Long, val accent: Long, val star: Long) : BorderStyle
}

enum class BorderTier(val label: String) { SIMPLE("Polos"), GRADIENT("Gradien"), PATTERN("Motif") }

/** One avatar border in the store. [id] is the key the backend will store (`ownedBorders`, `equippedBorder`). */
data class AvatarBorder(val id: String, val name: String, val price: Int, val tier: BorderTier, val style: BorderStyle)

/**
 * The store's borders. The cheapest is a single color (100 coins); more complex designs cost more.
 * When the backend has a `GET /store/borders`, this list becomes its fallback.
 */
object BorderCatalog {
    val all: List<AvatarBorder> = listOf(
        AvatarBorder("solid_blue", "Biru Legaloo", 100, BorderTier.SIMPLE, BorderStyle.Solid(0xFF1F4FA3)),
        AvatarBorder("solid_red", "Merah Semangat", 150, BorderTier.SIMPLE, BorderStyle.Solid(0xFFD93A3A)),
        AvatarBorder("solid_green", "Hijau Daun", 200, BorderTier.SIMPLE, BorderStyle.Solid(0xFF2E9E5B)),
        AvatarBorder("gradient_sunset", "Senja", 350, BorderTier.GRADIENT, BorderStyle.Gradient(listOf(0xFFFAB826, 0xFFF0629B, 0xFF7B4FB8, 0xFFFAB826))),
        AvatarBorder("gradient_rainbow", "Pelangi", 450, BorderTier.GRADIENT, BorderStyle.Gradient(listOf(0xFFD93A3A, 0xFFFAB826, 0xFF2E9E5B, 0xFF1F9BD9, 0xFF7B4FB8, 0xFFD93A3A))),
        AvatarBorder("pattern_stars", "Malam Berbintang", 500, BorderTier.PATTERN, BorderStyle.StarPattern(base = 0xFF1B2A4E, accent = 0xFF3A5BA8, star = 0xFFFAB826)),
    )

    fun byId(id: String?): AvatarBorder? = all.firstOrNull { it.id == id }
}

// ---------------- Wallet ----------------

/**
 * The account's wallet as the server last sent it (`GET /me/wallet`), kept on the phone so it shows offline.
 * [weeklyStreak] and [coinMultiplier] are null until the server answered once.
 *
 * [fromServer] is false for a copy written by the app before the backend existed: its coins and borders are not
 * shown (the server recalculated coins from stars); only its bio is moved once with `POST /me/wallet/import`.
 */
@Serializable
data class WalletState(
    val coins: Int = 0,
    val ownedBorders: List<String> = emptyList(),
    val equippedBorder: String? = null,
    val bio: String = "",
    val weeklyStreak: Int? = null,
    val coinMultiplier: Double? = null,
    val fromServer: Boolean = false,
)

internal fun WalletDto.toState() = WalletState(coins, ownedBorders, equippedBorder, bio, weeklyStreak, coinMultiplier, fromServer = true)

/** One coin payout, for the "coins fly into the wallet" animation. */
data class CoinReward(
    val coins: Int,
    val multiplier: Double,
    val weeklyStreak: Int,
    val balanceBefore: Int,
    val balanceAfter: Int,
)

sealed interface PurchaseResult {
    data object Bought : PurchaseResult
    /** [message] is the server's `detail` (e.g. "Koinmu kurang 50."); [positive] for "already owned". */
    data class Failed(val message: String, val positive: Boolean = false) : PurchaseResult
}

const val BIO_MAX = 120

/**
 * Coins, borders and bio of the logged-in account. The server is the source of truth: every change is a call, and
 * every answer replaces the copy kept in SharedPreferences (per account, by email) for offline display.
 * Call [init] once at startup and [refresh] after login / on Home.
 */
object CoinWallet {
    private const val PREFS = "legaloo_wallet"
    private var prefs: SharedPreferences? = null

    private val _state = MutableStateFlow(WalletState())
    val state: StateFlow<WalletState> = _state.asStateFlow()

    private val _store = MutableStateFlow(BorderCatalog.all)
    /** The borders on sale, in shop order (`GET /store/borders`); the app's catalog until it loaded. */
    val store: StateFlow<List<AvatarBorder>> = _store.asStateFlow()

    private val _rewards = MutableSharedFlow<CoinReward>(extraBufferCapacity = 4)
    /** Every payout, for the app-wide coin animation. */
    val rewards: SharedFlow<CoinReward> = _rewards.asSharedFlow()

    /** A bio written before the backend existed, waiting for `POST /me/wallet/import`. */
    @Volatile private var legacyBio: String? = null

    fun init(context: Context) {
        if (prefs == null) prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        reload()
    }

    private fun key(): String = "wallet_" + (SessionStore.userEmail ?: "guest").lowercase()

    /** The account was deleted: removes its stored copy (coins, borders, bio). Call before the session is cleared. */
    fun forgetAccount() {
        prefs?.edit()?.remove(key())?.apply()
        legacyBio = null
        _state.value = WalletState()
    }

    /** Loads the logged-in account's stored copy (call after login/logout). */
    fun reload() {
        val stored = prefs?.getString(key(), null)
            ?.let { runCatching { ApiClient.json.decodeFromString(WalletState.serializer(), it) }.getOrNull() }
        _store.value = BorderCatalog.all
        if (stored == null || stored.fromServer) {
            legacyBio = null
            _state.value = stored ?: WalletState()
        } else {
            legacyBio = stored.bio.trim().take(BIO_MAX).takeIf { it.isNotEmpty() }
            _state.value = WalletState()
        }
    }

    private fun save(new: WalletState) {
        _state.value = new
        prefs?.edit()?.putString(key(), ApiClient.json.encodeToString(WalletState.serializer(), new))?.apply()
    }

    /** The server's wallet, with bio/border changes still waiting in the offline queue laid over it. */
    private suspend fun apply(dto: WalletDto) = save(dto.toState().withEdits(LegalooRepository.pendingProfileEdits()))

    /** A wallet answer received while sending the offline queue. */
    suspend fun onServerWallet(dto: WalletDto) = apply(dto)

    /**
     * `GET /me/wallet`. The first time, a bio kept on the phone is moved to the server when its bio is still empty.
     * Throws [ApiException].
     */
    suspend fun refresh() {
        var wallet = ApiClient.get<WalletDto>(GamificationApi.WALLET)
        val bio = legacyBio
        if (bio != null && wallet.bio.isEmpty()) {
            wallet = try {
                ApiClient.post<BioImportRequest, WalletDto>(GamificationApi.WALLET_IMPORT, BioImportRequest(bio))
            } catch (e: ApiException) {
                if (e.isOffline) throw e // offline: try again next time
                wallet // refused: keep the server's (empty) bio
            }
        }
        legacyBio = null
        apply(wallet)
    }

    /** `GET /store/borders`. Throws [ApiException]; the catalog stays shown then. */
    suspend fun loadStore() {
        val list = ApiClient.get<List<StoreBorderDto>>(GamificationApi.STORE_BORDERS).mapNotNull { it.toAvatarBorder() }
        _store.value = list
        known.putAll(list.associateBy { it.id })
    }

    /** Borders seen in the store, so an owned one taken off sale can still be drawn. */
    private val known = java.util.concurrent.ConcurrentHashMap<String, AvatarBorder>()

    /** How to draw border [id]: from the store, else the app's catalog. */
    fun border(id: String?): AvatarBorder? = id?.let { _store.value.firstOrNull { b -> b.id == it } ?: known[it] ?: BorderCatalog.byId(it) }

    suspend fun buy(borderId: String): PurchaseResult = try {
        apply(ApiClient.postEmpty<WalletDto>(GamificationApi.buyBorder(borderId)))
        PurchaseResult.Bought
    } catch (e: ApiException) {
        // Another device may have bought it or spent the coins: show the server's numbers.
        if (e.status == 409) runCatching { refresh() }
        PurchaseResult.Failed(e.detail, positive = e.status == 409 && e.field == "owned")
    }

    /**
     * Puts on an owned border, or takes it off with null. Offline it is shown at once and queued (see [editProfile]).
     * Returns true when it was only saved on the phone. Throws [ApiException] when the server refuses it.
     */
    suspend fun equip(borderId: String?): Boolean {
        val request = if (borderId == null) ProfileUpdateRequest(clearBorder = true) else ProfileUpdateRequest(equippedBorder = borderId)
        return editProfile(PROFILE_FIELD_BORDER, request) { it.copy(equippedBorder = borderId) }
    }

    /** Same as [equip] for the bio. Throws [ApiException] (422 over [BIO_MAX] characters). */
    suspend fun updateBio(bio: String): Boolean {
        val text = bio.trim().take(BIO_MAX)
        return editProfile(PROFILE_FIELD_BIO, ProfileUpdateRequest(bio = text)) { it.copy(bio = text) }
    }

    /**
     * Online: `PATCH /me/profile`, and an older queued change of the same field is dropped (the newest write wins).
     * Offline: the change waits in the Room queue (one per field, last write wins) and is shown at once with [local];
     * the sync sends it later. Buying a border is not queued: coins are the server's to count.
     */
    private suspend fun editProfile(field: String, request: ProfileUpdateRequest, local: (WalletState) -> WalletState): Boolean {
        if (Connectivity.online.value) {
            try {
                val wallet = ApiClient.patch<ProfileUpdateRequest, WalletDto>(GamificationApi.PROFILE, request)
                LegalooRepository.dropProfileEdit(field)
                apply(wallet)
                return false
            } catch (e: ApiException) {
                if (!e.isOffline) throw e
            }
        }
        if (!LegalooRepository.queueProfileEdit(field, request)) throw ApiException(ApiException.OFFLINE, ApiClient.NETWORK_ERROR)
        save(local(_state.value))
        return true
    }

    /**
     * Coins from a server answer (`coinsEarned`, `coinMultiplier`, `coinsBalance`): the wallet takes the balance and,
     * when coins were earned and [animate] is set, the coin animation plays. Returns the payout, or null when none.
     * A server without coin fields ([balance] null) changes nothing.
     */
    @Synchronized
    fun onServerCoins(earned: Int?, multiplier: Double?, balance: Int?, weeklyStreak: Int, animate: Boolean = true): CoinReward? {
        if (balance == null) return null
        val s = _state.value
        save(s.copy(coins = balance, weeklyStreak = weeklyStreak, coinMultiplier = multiplier ?: s.coinMultiplier))
        val coins = earned ?: 0
        if (coins <= 0) return null
        val reward = CoinReward(coins, multiplier ?: 1.0, weeklyStreak, (balance - coins).coerceAtLeast(0), balance)
        if (animate) _rewards.tryEmit(reward)
        return reward
    }

    /**
     * Offline: a preview of the coins with [CoinRules], shown until `/sync` sends the server's balance.
     * Returns null when no new stars were earned.
     */
    @Synchronized
    fun preview(previousBest: Int, newBest: Int, streakCount: Int): CoinReward? {
        val weekly = CoinRules.weeklyStreak(streakCount)
        val coins = CoinRules.coinsFor(previousBest, newBest, weekly)
        if (coins <= 0) return null
        val s = _state.value
        save(s.copy(coins = s.coins + coins))
        val reward = CoinReward(coins, CoinRules.multiplier(weekly), weekly, s.coins, s.coins + coins)
        _rewards.tryEmit(reward)
        return reward
    }
}

// ---------------- Study day (for reminders) ----------------

/**
 * Remembers the last WIB day the student finished something, so a reminder isn't sent on a day the streak is already
 * earned. Also keeps the last known streak for the reminder text. Lives in the session prefs file's neighbour so the
 * alarm receiver can read it without the app running.
 */
object StudyLog {
    private const val PREFS = "legaloo_study_log"
    private const val KEY_LAST_DAY = "last_study_day"
    private const val KEY_STREAK = "streak"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private var appContext: Context? = null

    fun init(context: Context) {
        if (appContext == null) appContext = context.applicationContext
    }

    /** A level, exam or Judge case was finished today. */
    fun markStudiedToday() {
        appContext?.let { prefs(it).edit().putString(KEY_LAST_DAY, todayWib().toString()).apply() }
    }

    /**
     * Fresh progress from the server: today's daily target reached counts as studied, and the streak is kept for the
     * reminder text.
     */
    fun onProgress(progress: UserProgress) {
        val context = appContext ?: return
        prefs(context).edit().putInt(KEY_STREAK, progress.streakCount).apply()
        val goalReached = progress.dailyGoalMinutes > 0 && progress.minutesStudied >= progress.dailyGoalMinutes
        val todayDone = progress.week.getOrNull(todayWib().dayOfWeek.value - 1)?.completed == true
        if (goalReached || todayDone) markStudiedToday()
    }

    /** The account was deleted: forgets its study days and streak. */
    fun clear() {
        appContext?.let { prefs(it).edit().clear().apply() }
    }

    fun studiedToday(context: Context): Boolean = prefs(context).getString(KEY_LAST_DAY, null) == todayWib().toString()

    fun streak(context: Context): Int = prefs(context).getInt(KEY_STREAK, 0)
}
