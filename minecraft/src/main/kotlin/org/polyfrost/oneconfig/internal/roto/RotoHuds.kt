package org.polyfrost.oneconfig.internal.roto

//? if > 1.8.9 {
import net.minecraft.client.Minecraft
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.ItemStack
import org.polyfrost.oneconfig.api.hud.v1.Hud
import org.polyfrost.oneconfig.api.hud.v1.TextHud
import kotlin.math.roundToInt

private const val FAST = 50_000_000L
private const val SLOW = 250_000_000L

private val mc: Minecraft get() = Minecraft.getInstance()

/** Base of the inbuilt text HUDs, which refresh on a fixed interval and start at a set spot when shown by default */
abstract class RotoTextHud(
    id: String,
    title: String,
    category: Hud.Category,
    prefix: String = "",
    private val interval: Long = SLOW,
    private val startAt: Pair<Float, Float>? = null,
) : TextHud("roto_$id.yml", title, category, prefix) {
    override fun updateFrequency(): Long = interval
    override fun showByDefault(): Boolean = startAt != null
    override fun defaultPosition(): Pair<Float, Float>? = startAt
}

class ToggleSprintHud : RotoTextHud("toggle_sprint", "Toggle Sprint", Hud.Category.PLAYER, interval = FAST) {
    override fun getText(): String {
        val player = mc.player ?: return "[Sprint]"
        return when {
            ToggleSprintModule.active -> "[Sprinting (Toggled)]"
            player.isSprinting -> "[Sprinting]"
            else -> "[Walking]"
        }
    }
}

class KeystrokesHud : RotoTextHud("keystrokes", "Keystrokes", Hud.Category.COMBAT, interval = FAST, startAt = 10f to 90f) {
    private fun key(label: String, down: Boolean) = if (down) "[$label]" else " $label "

    override fun getText(): String {
        val o = mc.options
        return buildString {
            append("    ").append(key("W", o.keyUp.isDown)).append('\n')
            append(key("A", o.keyLeft.isDown)).append(key("S", o.keyDown.isDown)).append(key("D", o.keyRight.isDown)).append('\n')
            append(key("LMB", o.keyAttack.isDown)).append(' ').append(key("RMB", o.keyUse.isDown)).append('\n')
            append(key("SPACE", o.keyJump.isDown))
        }
    }
}

class CpsHud : RotoTextHud("cps", "CPS Counter", Hud.Category.COMBAT, "CPS: ", FAST, 10f to 28f) {
    override fun getText(): String = "${RotoState.cps(0)} | ${RotoState.cps(1)}"
}

class FpsHud : RotoTextHud("fps", "FPS Counter", Hud.Category.INFO, "FPS: ", startAt = 10f to 10f) {
    override fun getText(): String = mc.fps.toString()
}

class PingHud : RotoTextHud("ping", "Ping Display", Hud.Category.INFO, "Ping: ", 1_000_000_000L, 10f to 46f) {
    override fun getText(): String {
        val player = mc.player ?: return "0 ms"
        val latency = mc.connection?.getPlayerInfo(player.uuid)?.latency ?: 0
        return "$latency ms"
    }
}

class CoordinatesHud : RotoTextHud("coordinates", "Coordinates", Hud.Category.INFO, "XYZ: ", FAST, 10f to 64f) {
    override fun getText(): String {
        val p = mc.player ?: return "0, 0, 0"
        return "${p.x.toInt()}, ${p.y.toInt()}, ${p.z.toInt()}"
    }
}

class DirectionHud : RotoTextHud("direction", "Direction HUD", Hud.Category.INFO, "Facing: ", FAST) {
    private val names = arrayOf("South", "South West", "West", "North West", "North", "North East", "East", "South East")

    override fun getText(): String {
        val p = mc.player ?: return names[0]
        val yaw = ((p.yRot % 360f) + 360f) % 360f
        return names[(yaw / 45f).roundToInt() % 8]
    }
}

class BiomeHud : RotoTextHud("biome", "Biome Display", Hud.Category.INFO, "Biome: ") {
    override fun getText(): String {
        val p = mc.player ?: return "Unknown"
        val level = mc.level ?: return "Unknown"
        // the key prints as "ResourceKey[registry / namespace:path]", which reads the same on every version
        val key = level.getBiome(p.blockPosition()).unwrapKey().map { it.toString() }.orElse(null) ?: return "Unknown"
        return key.substringAfterLast(':').removeSuffix("]").split('_').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
    }
}

class ClockHud : TextHud.DateTime("", "HH:mm:ss", title = "Clock HUD")

private fun durability(stack: ItemStack): String? {
    if (stack.isEmpty || !stack.isDamageableItem) return null
    val max = stack.maxDamage
    val left = max - stack.damageValue
    return "$left/$max (${if (max > 0) left * 100 / max else 0}%)"
}

class ArmorHud : RotoTextHud("armor", "Armor HUD", Hud.Category.COMBAT) {
    private val slots = arrayOf(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)

    override fun getText(): String {
        val p = mc.player ?: return "No armor"
        val lines = slots.mapNotNull { slot ->
            val stack = p.getItemBySlot(slot)
            if (stack.isEmpty) null else stack.hoverName.string + (durability(stack)?.let { ": $it" } ?: "")
        }
        return if (lines.isEmpty()) "No armor" else lines.joinToString("\n")
    }
}

class DurabilityHud : RotoTextHud("durability", "Durability HUD", Hud.Category.COMBAT) {
    override fun getText(): String {
        val stack = mc.player?.mainHandItem ?: return "No item"
        if (stack.isEmpty) return "No item"
        return stack.hoverName.string + (durability(stack)?.let { ": $it" } ?: "")
    }
}

private val ROMAN = arrayOf("", " II", " III", " IV", " V", " VI", " VII", " VIII", " IX", " X")

private fun effectName(effect: MobEffectInstance): String {
    val level = effect.amplifier
    return effect.effect.value().displayName.string + (ROMAN.getOrNull(level) ?: " ${level + 1}")
}

private fun effectTime(effect: MobEffectInstance): String {
    if (effect.isInfiniteDuration) return "∞"
    val seconds = effect.duration / 20
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

class PotionHud : RotoTextHud("potion", "Potion HUD", Hud.Category.PLAYER) {
    override fun getText(): String {
        val effects = mc.player?.activeEffects ?: return "No effects"
        return if (effects.isEmpty()) "No effects" else effects.joinToString("\n", transform = ::effectName)
    }
}

class StatusEffectTimersHud : RotoTextHud("effect_timers", "Status Effect Timers", Hud.Category.PLAYER) {
    override fun getText(): String {
        val effects = mc.player?.activeEffects ?: return "No effects"
        if (effects.isEmpty()) return "No effects"
        // the ones about to run out first
        return effects.sortedBy { if (it.isInfiniteDuration) Int.MAX_VALUE else it.duration }
            .joinToString("\n") { "${effectName(it)} ${effectTime(it)}" }
    }
}

class HitIndicatorHud : RotoTextHud("hit_indicator", "Hit Indicator", Hud.Category.COMBAT, interval = FAST) {
    override fun getText(): String {
        val hit = RotoState.lastHit ?: return "No target"
        if (System.currentTimeMillis() - hit.time > 3000L) return "No target"
        val health = (hit.target as? LivingEntity)?.takeIf { it.isAlive }?.let { " | %.1f HP".format(it.health) } ?: ""
        return "${hit.name}$health | %.2f blocks | Combo ${hit.combo}".format(hit.distance)
    }
}
//?}
