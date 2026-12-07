package org.ambatujudge.legaloo.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.ambatujudge.legaloo.data.AvatarBorder
import org.ambatujudge.legaloo.data.remote.ApiException
import org.ambatujudge.legaloo.data.BorderTier
import org.ambatujudge.legaloo.data.CoinWallet
import org.ambatujudge.legaloo.data.PurchaseResult

/**
 * The border store popup: the six borders by tier, each with BELI (enough coins), the price in grey (not enough),
 * or PAKAI / DIPAKAI once owned. [avatar] draws the student's face inside each preview.
 */
@Composable
fun BorderStoreDialog(onDismiss: () -> Unit, avatar: @Composable () -> Unit = { Text("🦁", fontSize = 22.sp) }) {
    val wallet by CoinWallet.state.collectAsState()
    val borders by CoinWallet.store.collectAsState()
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var justBought by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val appear = remember { MutableTransitionState(false).apply { targetState = true } }
    // Names, prices and what is on sale come from the server; the balance too (it may have changed elsewhere).
    LaunchedEffect(Unit) {
        try { CoinWallet.loadStore() } catch (_: ApiException) { }
        try { CoinWallet.refresh() } catch (_: ApiException) { }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        AnimatedVisibility(visibleState = appear, enter = scaleIn(spring(dampingRatio = 0.6f, stiffness = 500f), initialScale = 0.8f) + fadeIn()) {
            Column(
                Modifier.padding(horizontal = 20.dp).fillMaxWidth()
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(MaterialTheme.colorScheme.background)
                    .border(2.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraLarge)
                    .padding(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("TOKO BINGKAI", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp), color = MaterialTheme.colorScheme.primary)
                        Text("Hias foto profilmu", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                    }
                    Icon(
                        Icons.Filled.Close, contentDescription = "Tutup toko", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onDismiss).padding(6.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WalletChip(wallet.coins)
                    Spacer(Modifier.width(10.dp))
                    Text("1 ⭐ = 10 koin", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                message?.let { (text, good) ->
                    Spacer(Modifier.height(8.dp))
                    Text(text, style = MaterialTheme.typography.titleSmall, color = if (good) Color(0xFF2E9E5B) else MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(10.dp))
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BorderTier.entries.forEach { tier ->
                        val inTier = borders.filter { it.tier == tier }
                        if (inTier.isNotEmpty()) Text(tier.label.uppercase(), style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.2.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        inTier.forEach { border ->
                            StoreRow(
                                border = border,
                                owned = border.id in wallet.ownedBorders,
                                equipped = wallet.equippedBorder == border.id,
                                affordable = wallet.coins >= border.price,
                                celebrate = justBought == border.id,
                                avatar = avatar,
                                onBuy = {
                                    // Sent even when greyed out: the server's balance may differ, and it says how many are missing.
                                    if (!busy) scope.launch {
                                        busy = true
                                        message = when (val r = CoinWallet.buy(border.id)) {
                                            PurchaseResult.Bought -> { justBought = border.id; "\"${border.name}\" jadi milikmu! Ketuk PAKAI untuk memasangnya." to true }
                                            is PurchaseResult.Failed -> r.message to r.positive
                                        }
                                        busy = false
                                    }
                                },
                                onEquip = {
                                    if (!busy) scope.launch {
                                        busy = true
                                        val takeOff = wallet.equippedBorder == border.id
                                        message = try {
                                            // Offline it is saved on the phone and sent once online.
                                            val queued = CoinWallet.equip(if (takeOff) null else border.id)
                                            val done = if (takeOff) "Bingkai dilepas." else "Bingkai \"${border.name}\" dipasang!"
                                            (if (queued) "$done Dikirim otomatis saat online." else done) to true
                                        } catch (e: ApiException) {
                                            e.detail to false
                                        }
                                        busy = false
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreRow(
    border: AvatarBorder,
    owned: Boolean,
    equipped: Boolean,
    affordable: Boolean,
    celebrate: Boolean,
    avatar: @Composable () -> Unit,
    onBuy: () -> Unit,
    onEquip: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shake = remember { Animatable(0f) }
    val pop = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val shape = MaterialTheme.shapes.large
    Row(
        Modifier.fillMaxWidth()
            .graphicsLayer { translationX = shake.value; scaleX = pop.value; scaleY = pop.value }
            .clip(shape)
            .background(if (equipped) colors.primaryContainer else colors.surface)
            .border(2.dp, if (equipped) colors.primary else colors.outline, shape)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BorderPreview(border, size = 58.dp) { avatar() }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(border.name, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoinIcon(size = 16.dp)
                Spacer(Modifier.width(4.dp))
                Text(if (owned) "Dimiliki" else formatCoins(border.price), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        val label = when {
            equipped -> "DIPAKAI"
            owned -> "PAKAI"
            else -> "BELI"
        }
        val enabled = owned || affordable
        Row(
            Modifier.clip(CircleShape)
                .background(
                    when {
                        equipped -> colors.primary
                        owned -> colors.secondary
                        affordable -> CoinGold
                        else -> colors.surfaceVariant
                    },
                )
                .clickable {
                    if (owned) {
                        onEquip()
                        scope.launch { pop.snapTo(0.94f); pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 600f)) }
                    } else {
                        onBuy()
                        scope.launch {
                            if (affordable) {
                                pop.snapTo(0.9f); pop.animateTo(1f, spring(dampingRatio = 0.3f, stiffness = 500f))
                            } else {
                                repeat(3) { shake.animateTo(14f, tween(45)); shake.animateTo(-14f, tween(45)) }
                                shake.animateTo(0f, tween(45))
                            }
                        }
                    }
                }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (equipped) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                color = when {
                    equipped -> colors.onPrimary
                    enabled -> Color(0xFF1B2A4E)
                    else -> colors.onSurfaceVariant
                },
            )
        }
    }
    // Just bought: a little bounce of the whole row.
    LaunchedEffect(celebrate) {
        if (celebrate) {
            pop.snapTo(1.08f)
            pop.animateTo(1f, spring(dampingRatio = 0.3f, stiffness = 300f))
        }
    }
}
