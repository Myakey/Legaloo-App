package org.ambatujudge.legaloo.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * The backend contract for coins, the border store and the profile bio (backend update of 4 December 2026).
 * The server computes and stores coins; the app shows its numbers and only previews coins while offline.
 */
object GamificationApi {
    const val WALLET = "/me/wallet"                       // GET → WalletDto
    const val WALLET_IMPORT = "/me/wallet/import"         // POST BioImportRequest → WalletDto (one-time bio move)
    const val PROFILE = "/me/profile"                     // PATCH ProfileUpdateRequest → WalletDto
    const val STORE_BORDERS = "/store/borders"            // GET → List<StoreBorderDto>
    fun buyBorder(id: String) = "/store/borders/$id/buy"  // POST (no body) → WalletDto
}

/** `GET /me/wallet` and the answer of every wallet change. */
@Serializable
data class WalletDto(
    val coins: Int,
    val ownedBorders: List<String> = emptyList(),
    val equippedBorder: String? = null,
    val bio: String = "",
    val weeklyStreak: Int = 0,
    val coinMultiplier: Double = 1.0,
)

/** `PATCH /me/profile`: only the fields sent are changed. [clearBorder] takes the border off and wins over [equippedBorder]. */
@Serializable
data class ProfileUpdateRequest(val bio: String? = null, val equippedBorder: String? = null, val clearBorder: Boolean = false)

@Serializable
data class BioImportRequest(val bio: String)

/** One border on sale. [style] is drawn when the app knows its `type`; otherwise the app's own drawing for [id] is used. */
@Serializable
data class StoreBorderDto(
    val id: String,
    val name: String,
    val price: Int,
    val tier: String = "",
    val style: JsonObject? = null,
    val owned: Boolean = false,
) {
    fun toAvatarBorder(): AvatarBorder? {
        val known = BorderCatalog.byId(id)
        val tier = BorderTier.entries.firstOrNull { it.name == tier } ?: known?.tier ?: BorderTier.SIMPLE
        val style = style?.let(::parseBorderStyle) ?: known?.style ?: return null
        return AvatarBorder(id, name, price, tier, style)
    }
}

/** `{"type":"solid","color":"#1F4FA3"}`, `{"type":"gradient","colors":[…]}` or `{"type":"stars","base","accent","star"}`. */
internal fun parseBorderStyle(style: JsonObject): BorderStyle? {
    fun color(key: String): Long? = parseHexColor((style[key] as? JsonPrimitive)?.contentOrNull)
    return when ((style["type"] as? JsonPrimitive)?.contentOrNull) {
        "solid" -> color("color")?.let { BorderStyle.Solid(it) }
        "gradient" -> (style["colors"] as? JsonArray)
            ?.mapNotNull { parseHexColor((it as? JsonPrimitive)?.contentOrNull) }
            ?.takeIf { it.size >= 2 }
            ?.let { BorderStyle.Gradient(it) }
        "stars" -> {
            val base = color("base") ?: return null
            BorderStyle.StarPattern(base, color("accent") ?: base, color("star") ?: 0xFFFAB826)
        }
        else -> null
    }
}

/** "#RRGGBB" or "#AARRGGBB" to an ARGB long. */
internal fun parseHexColor(hex: String?): Long? {
    val digits = hex?.removePrefix("#") ?: return null
    val value = digits.toLongOrNull(16) ?: return null
    return when (digits.length) {
        6 -> 0xFF000000 or value
        8 -> value
        else -> null
    }
}
