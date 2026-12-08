package org.polyfrost.oneconfig.internal.roto

//? if > 1.8.9 {
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import net.minecraft.client.Minecraft
import net.minecraft.world.item.Item
import net.minecraft.world.item.Items
import org.polyfrost.compose.composables.NodeBox
import org.polyfrost.compose.composables.NodeColumn
import org.polyfrost.compose.composables.NodeMcText
import org.polyfrost.compose.composables.NodeRow
import org.polyfrost.compose.composables.NodeSpacer
import org.polyfrost.compose.composables.NodeText
import org.polyfrost.compose.composables.PolyModifier
import org.polyfrost.compose.composables.align
import org.polyfrost.compose.composables.background
import org.polyfrost.compose.composables.padding
import org.polyfrost.compose.composables.size
import org.polyfrost.compose.layout.PolyAlign
import org.polyfrost.compose.layout.PolyInsets
import org.polyfrost.compose.render.PolyColor
import org.polyfrost.oneconfig.api.hud.v1.Hud
import org.polyfrost.oneconfig.internal.ui.hud.HudFontFaces

private const val FAST = 50_000_000L
private const val SLOW = 250_000_000L

private val mc: Minecraft get() = Minecraft.getInstance()

/**
 * Movement and mouse keys laid out as a grid of equal tiles, each lighting up while its key is held
 */
class KeystrokesHud : Hud("roto_keystrokes.yml", "Keystrokes", Category.COMBAT) {
    private companion object {
        const val KEY = 22f
        const val GAP = 2f
        const val ROW = KEY * 3 + GAP * 2
        const val HALF = (ROW - GAP) / 2
        const val SPACE_HEIGHT = 12f
        const val RADIUS = 4f

        const val W = 1
        const val A = 2
        const val S = 4
        const val D = 8
        const val LMB = 16
        const val RMB = 32
        const val SPACE = 64

        val IDLE = PolyColor(0x80000000.toInt())
        val HELD = PolyColor(0xD9FFFFFF.toInt())
        val HELD_TEXT = PolyColor(0xFF10181C.toInt())
        val NO_SHADOW = PolyColor(0)
    }

    private var held: MutableState<Int> = mutableStateOf(0)
    private val fonts = HudFontFaces()

    init {
        padLeft = 2f
        padRight = 2f
        padTop = 2f
        padBottom = 2f
        fontFamily = HUD_FONT
    }

    @Composable
    private fun Key(label: String, bit: Int, width: Float, height: Float, scale: Float, font: String?) {
        val down = held.value and bit != 0
        NodeBox(modifier = PolyModifier.size(width * scale, height * scale).background(if (down) HELD else IDLE, RADIUS * scale)) {
            val color = if (down) HELD_TEXT else PolyColor(textColor)
            if (font != null) {
                NodeText(label, color, 8f * scale, false, NO_SHADOW, 0f, font, PolyModifier.align(PolyAlign.Center))
            } else if (label.isNotEmpty()) {
                NodeMcText(text = label, color = color, shadow = false, scale = scale, modifier = PolyModifier.align(PolyAlign.Center))
            }
        }
    }

    @Composable
    override fun Content() {
        val scale = textScale
        // read here so a font that finishes loading is picked up on the next pass
        val font = if (fontFamily.isEmpty()) null else fonts.resolve(fontFamily, 600, false)
        NodeBox(modifier = PolyModifier.padding(PolyInsets(padLeft * scale, padTop * scale, padRight * scale, padBottom * scale))) {
            NodeColumn(gap = GAP * scale) {
                NodeRow(gap = GAP * scale) {
                    NodeSpacer(KEY * scale, KEY * scale)
                    Key("W", W, KEY, KEY, scale, font)
                    NodeSpacer(KEY * scale, KEY * scale)
                }
                NodeRow(gap = GAP * scale) {
                    Key("A", A, KEY, KEY, scale, font)
                    Key("S", S, KEY, KEY, scale, font)
                    Key("D", D, KEY, KEY, scale, font)
                }
                NodeRow(gap = GAP * scale) {
                    Key("LMB", LMB, HALF, KEY, scale, font)
                    Key("RMB", RMB, HALF, KEY, scale, font)
                }
                Key("", SPACE, ROW, SPACE_HEIGHT, scale, font)
            }
        }
    }

    override fun update(): Boolean {
        val o = mc.options
        var mask = 0
        if (o.keyUp.isDown) mask = mask or W
        if (o.keyLeft.isDown) mask = mask or A
        if (o.keyDown.isDown) mask = mask or S
        if (o.keyRight.isDown) mask = mask or D
        if (o.keyAttack.isDown) mask = mask or LMB
        if (o.keyUse.isDown) mask = mask or RMB
        if (o.keyJump.isDown) mask = mask or SPACE
        if (mask == held.value) return false
        held.value = mask
        return true
    }

    override fun updateFrequency(): Long = 16_000_000L

    override fun setup() {
        super.setup()
        update()
    }

    override fun defaultPosition(): Pair<Float, Float> = 8f to 106f
    override fun showByDefault(): Boolean = true

    override fun minimumSize(): Pair<Float, Float> =
        (padLeft + padRight + ROW) to (padTop + padBottom + KEY * 3 + SPACE_HEIGHT + GAP * 3)

    override fun clone(): Hud = (super.clone() as KeystrokesHud).also {
        it.held = mutableStateOf(0)
    }
}

class SpeedHud : RotoTextHud("speed", "Speedometer", Hud.Category.PLAYER, "Speed: ", FAST) {
    override fun getText(): String = "%.2f m/s".format(RotoState.speed)
}

class ReachHud : RotoTextHud("reach", "Reach Display", Hud.Category.COMBAT, "Reach: ", FAST) {
    override fun getText(): String {
        val hit = RotoState.lastHit ?: return "0.00"
        return "%.2f".format(hit.distance)
    }
}

class ComboHud : RotoTextHud("combo", "Combo Counter", Hud.Category.COMBAT, "Combo: ", FAST) {
    override fun getText(): String {
        val hit = RotoState.lastHit ?: return "0"
        return if (System.currentTimeMillis() - hit.time > 3000L) "0" else hit.combo.toString()
    }
}

class MemoryHud : RotoTextHud("memory", "Memory Usage", Hud.Category.INFO, "Mem: ", 1_000_000_000L) {
    override fun getText(): String {
        val runtime = Runtime.getRuntime()
        val used = (runtime.totalMemory() - runtime.freeMemory()) / 1_048_576L
        val max = runtime.maxMemory() / 1_048_576L
        return "$used/$max MB (${if (max > 0) used * 100 / max else 0}%)"
    }
}

class ServerAddressHud : RotoTextHud("server", "Server Address", Hud.Category.INFO, "IP: ", 1_000_000_000L) {
    override fun getText(): String = mc.currentServer?.ip ?: "Singleplayer"
}

class PlayerCountHud : RotoTextHud("players", "Player Count", Hud.Category.INFO, "Players: ", 1_000_000_000L) {
    override fun getText(): String = (mc.connection?.onlinePlayers?.size ?: 0).toString()
}

class HealthHud : RotoTextHud("health", "Health Display", Hud.Category.PLAYER, "HP: ", FAST) {
    override fun getText(): String {
        val p = mc.player ?: return "0"
        return "%.1f / %.0f".format(p.health, p.maxHealth)
    }
}

class SaturationHud : RotoTextHud("saturation", "Saturation Display", Hud.Category.PLAYER, "Food: ") {
    override fun getText(): String {
        val food = mc.player?.foodData ?: return "0"
        return "${food.foodLevel} (+%.1f)".format(food.saturationLevel)
    }
}

class LightLevelHud : RotoTextHud("light", "Light Level", Hud.Category.INFO, "Light: ") {
    override fun getText(): String {
        val p = mc.player ?: return "0"
        val level = mc.level ?: return "0"
        return level.getMaxLocalRawBrightness(p.blockPosition()).toString()
    }
}

class RotationHud : RotoTextHud("rotation", "Pitch & Yaw", Hud.Category.PLAYER, interval = FAST) {
    override fun getText(): String {
        val p = mc.player ?: return "Yaw 0.0 | Pitch 0.0"
        val yaw = ((p.yRot + 180f) % 360f + 360f) % 360f - 180f
        return "Yaw %.1f | Pitch %.1f".format(yaw, p.xRot)
    }
}

class PlaytimeHud : RotoTextHud("playtime", "Session Playtime", Hud.Category.INFO, "Session: ", 1_000_000_000L) {
    override fun getText(): String {
        val seconds = (System.currentTimeMillis() - RotoState.sessionStart) / 1000L
        return "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    }
}

class ItemCounterHud : RotoTextHud("item_counter", "Item Counter", Hud.Category.COMBAT) {
    private val tracked: List<Pair<String, Item>> = listOf(
        "Pearls" to Items.ENDER_PEARL,
        "Gapples" to Items.GOLDEN_APPLE,
        "Totems" to Items.TOTEM_OF_UNDYING,
        "Arrows" to Items.ARROW,
    )

    override fun getText(): String {
        val inventory = mc.player?.inventory ?: return tracked.joinToString("\n") { "${it.first}: 0" }
        val counts = IntArray(tracked.size)
        for (slot in 0 until inventory.containerSize) {
            val stack = inventory.getItem(slot)
            if (stack.isEmpty) continue
            val index = tracked.indexOfFirst { it.second === stack.item }
            if (index >= 0) counts[index] += stack.count
        }
        return tracked.indices.joinToString("\n") { "${tracked[it].first}: ${counts[it]}" }
    }
}
//?}
