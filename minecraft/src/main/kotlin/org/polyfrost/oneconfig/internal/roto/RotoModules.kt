package org.polyfrost.oneconfig.internal.roto

//? if > 1.8.9 {
import com.mojang.blaze3d.platform.InputConstants
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.Screens
import net.kyori.adventure.text.Component as AdventureComponent
import net.kyori.adventure.text.format.NamedTextColor
import net.minecraft.client.CloudStatus
import net.minecraft.client.Minecraft
import net.minecraft.client.OptionInstance
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.DeathScreen
import net.minecraft.client.gui.screens.PauseScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen
import net.minecraft.client.gui.screens.options.OptionsScreen
import net.minecraft.client.gui.screens.options.controls.ControlsScreen
import net.minecraft.client.gui.screens.packs.PackSelectionScreen
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.Entity
import org.apache.logging.log4j.LogManager
import org.polyfrost.oneconfig.api.event.v1.EventManager
import org.polyfrost.oneconfig.api.event.v1.events.AttackEntityEvent
import org.polyfrost.oneconfig.api.event.v1.events.ChatEvent
import org.polyfrost.oneconfig.api.event.v1.events.MouseInputEvent
import org.polyfrost.oneconfig.api.event.v1.events.TickEvent
import org.polyfrost.oneconfig.api.hud.v1.HudManager
import org.polyfrost.oneconfig.api.platform.v1.Platform
import org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi
import org.polyfrost.oneconfig.api.ui.v1.keybind.KeybindHelper
import org.polyfrost.oneconfig.api.ui.v1.platform.VanillaHud
import org.polyfrost.oneconfig.api.ui.v1.platform.VanillaHudElement

/** Input and combat state shared by the inbuilt HUDs */
object RotoState {
    class Hit(val target: Entity, val name: String, val distance: Float, val combo: Int, val time: Long)

    private val clicks = arrayOf(ArrayDeque<Long>(), ArrayDeque<Long>())

    @Volatile
    var lastHit: Hit? = null

    /** Horizontal speed in blocks per second, measured each tick */
    @Volatile
    var speed = 0.0

    val sessionStart = System.currentTimeMillis()

    fun click(button: Int) {
        if (button !in clicks.indices) return
        synchronized(clicks) { clicks[button].addLast(System.currentTimeMillis()) }
    }

    fun cps(button: Int): Int = synchronized(clicks) {
        val queue = clicks[button]
        val cutoff = System.currentTimeMillis() - 1000L
        while (queue.isNotEmpty() && queue.first() < cutoff) queue.removeFirst()
        queue.size
    }
}

/** Read by the mixins of the inbuilt modules */
object RotoHooks {
    @JvmStatic
    fun hideTabHeader(): Boolean = TabListModule.enabled && TabListModule.hideHeader

    @JvmStatic
    fun hideTabFooter(): Boolean = TabListModule.enabled && TabListModule.hideFooter

    @JvmStatic
    fun hideBossBar(): Boolean = BossBarModule.enabled && BossBarModule.hide
}

/**
 * Holds a vanilla option at the value a module wants and puts the player's own value back once no module wants it
 */
private class OptionOverride<T : Any>(private val option: () -> OptionInstance<T>) {
    private var saved: T? = null

    fun apply(wanted: T?): Boolean {
        val opt = option()
        if (wanted != null) {
            if (saved == null) saved = opt.get()
            if (opt.get() != wanted) {
                opt.set(wanted)
                return true
            }
            return false
        }
        val restore = saved ?: return false
        saved = null
        if (opt.get() == restore) return false
        opt.set(restore)
        return true
    }
}

@OptIn(ExperimentalOneConfigUiApi::class)
object RotoModules {
    private val LOGGER = LogManager.getLogger("Roto Menu/Modules")
    private const val KEYBIND_CATEGORY = "Roto Menu"

    private val mc: Minecraft get() = Minecraft.getInstance()

    private val modules = listOf(
        ToggleSprintModule, CrosshairModule, ZoomModule, HitIndicatorModule, DamageTiltModule,
        ChatTimestampsModule, ChatStylingModule, TabListModule, ScoreboardModule, BossBarModule, HotbarModule,
        InventoryModule, GuiScaleModule,
        FullbrightModule, ToggleSneakModule, StaticFovModule, ViewBobbingModule, PerformanceModule, AutoRespawnModule,
        MainMenuModule, PauseMenuModule, OptionsMenuModule, ControlsMenuModule, MultiplayerMenuModule,
        WorldSelectionModule, CreateWorldModule, ResourcePacksModule, MenuBackgroundModule, HudEditorModule,
    )

    private val menus: List<Pair<Class<out Screen>, MenuModule>> = listOf(
        TitleScreen::class.java to MainMenuModule,
        PauseScreen::class.java to PauseMenuModule,
        OptionsScreen::class.java to OptionsMenuModule,
        ControlsScreen::class.java to ControlsMenuModule,
        JoinMultiplayerScreen::class.java to MultiplayerMenuModule,
        SelectWorldScreen::class.java to WorldSelectionModule,
        CreateWorldScreen::class.java to CreateWorldModule,
        PackSelectionScreen::class.java to ResourcePacksModule,
    )

    @Volatile
    private var zoomHeld = false
    private var zoomSmoothBefore: Boolean? = null
    private var sprintHeld = false
    private var nightVisionOurs = false
    private var deathTicks = 0
    private var lastX = 0.0
    private var lastZ = 0.0

    private val zoomFov = OptionOverride { mc.options.fov() }
    private val sprintToggle = OptionOverride { mc.options.toggleSprint() }
    private val damageTilt = OptionOverride { mc.options.damageTiltStrength() }
    private val chatOpacity = OptionOverride { mc.options.chatOpacity() }
    private val chatBackground = OptionOverride { mc.options.textBackgroundOpacity() }
    private val chatScale = OptionOverride { mc.options.chatScale() }
    private val chatWidth = OptionOverride { mc.options.chatWidth() }
    private val chatSpacing = OptionOverride { mc.options.chatLineSpacing() }
    private val guiScale = OptionOverride { mc.options.guiScale() }
    private val menuBlur = OptionOverride { mc.options.menuBackgroundBlurriness() }
    private val panoramaSpeed = OptionOverride { mc.options.panoramaSpeed() }
    private val darkLoading = OptionOverride { mc.options.darkMojangStudiosBackground() }
    private val hideSplash = OptionOverride { mc.options.hideSplashTexts() }
    private val gamma = OptionOverride { mc.options.gamma() }
    private val sneakToggle = OptionOverride { mc.options.toggleCrouch() }
    private val fovEffects = OptionOverride { mc.options.fovEffectScale() }
    private val bobbing = OptionOverride { mc.options.bobView() }
    private val entityShadows = OptionOverride { mc.options.entityShadows() }
    private val clouds = OptionOverride { mc.options.cloudStatus() }

    private val claims = HashMap<VanillaHudElement, AutoCloseable>()
    private var crosshairClaim: AutoCloseable? = null

    /** Creates the module configs, which has to happen before the config system initializes */
    @JvmStatic
    fun register() {
        LOGGER.info("Registering {} inbuilt modules", modules.size)
        KeybindHelper.builder()
            .key(InputConstants.KEY_C)
            .name("Zoom")
            .category(KEYBIND_CATEGORY)
            .action { pressed: Boolean ->
                zoomHeld = pressed
                true
            }
            .register()
        KeybindHelper.builder()
            .name("Toggle Sprint")
            .category(KEYBIND_CATEGORY)
            .action { pressed: Boolean ->
                if (pressed) ToggleSprintModule.enabled = !ToggleSprintModule.enabled
                true
            }
            .register()

        EventManager.register(MouseInputEvent::class.java) { e ->
            if (e.state == MouseInputEvent.PRESSED) RotoState.click(e.button)
        }
        EventManager.register(AttackEntityEvent::class.java) { e -> onAttack(e) }
        EventManager.register(ChatEvent.Receive::class.java) { e -> stampChat(e) }
        EventManager.register(TickEvent.End::class.java) { _ ->
            runCatching(::tick).onFailure { LOGGER.error("An inbuilt module failed to tick", it) }
        }
        ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
            runCatching { styleMenu(screen) }.onFailure { LOGGER.error("Failed to style a menu", it) }
        }
    }

    @JvmStatic
    fun registerHuds() {
        HudManager.register(
            ToggleSprintHud(), KeystrokesHud(), CpsHud(), FpsHud(), PingHud(), CoordinatesHud(), DirectionHud(),
            BiomeHud(), ClockHud(), ArmorHud(), DurabilityHud(), PotionHud(), StatusEffectTimersHud(), HitIndicatorHud(),
            SpeedHud(), ReachHud(), ComboHud(), MemoryHud(), ServerAddressHud(), PlayerCountHud(), HealthHud(), SaturationHud(),
            LightLevelHud(), RotationHud(), PlaytimeHud(), ItemCounterHud(),
        )
    }

    private fun onAttack(e: AttackEntityEvent) {
        if (!HitIndicatorModule.enabled) return
        val target = e.getTarget<Any?>() as? Entity ?: return
        val player = mc.player ?: return
        val now = System.currentTimeMillis()
        val previous = RotoState.lastHit
        val combo = if (previous != null && previous.target === target && now - previous.time < 3000L) previous.combo + 1 else 1
        RotoState.lastHit = RotoState.Hit(target, target.name.string, player.distanceTo(target), combo, now)
    }

    private var stampPattern: String? = null
    private var stampFormatter: DateTimeFormatter? = null

    private fun stampChat(e: ChatEvent.Receive) {
        if (!ChatTimestampsModule.enabled) return
        val pattern = ChatTimestampsModule.format
        if (pattern != stampPattern) {
            stampPattern = pattern
            stampFormatter = runCatching { DateTimeFormatter.ofPattern(pattern) }.getOrNull()
        }
        val time = runCatching { stampFormatter?.let(LocalTime.now()::format) }.getOrNull() ?: return
        val stamp = if (ChatTimestampsModule.brackets) "[$time] " else "$time "
        e.message = AdventureComponent.text(stamp, NamedTextColor.GRAY).append(e.message)
    }

    private fun tick() {
        val options = mc.options
        val screen = Platform.screen().current<Any?>()
        val player = mc.player

        // Toggle Sprint
        val alwaysSprint = ToggleSprintModule.enabled && ToggleSprintModule.mode == 0
        sprintToggle.apply(if (ToggleSprintModule.enabled && ToggleSprintModule.mode == 1) true else null)
        if (alwaysSprint && player != null && screen == null) {
            options.keySprint.setDown(true)
            sprintHeld = true
        } else if (sprintHeld) {
            options.keySprint.setDown(false)
            sprintHeld = false
        }
        ToggleSprintModule.active = sprintHeld

        // Zoom
        val zooming = ZoomModule.enabled && zoomHeld && player != null && screen == null
        zoomFov.apply(if (zooming) ZoomModule.fov.toInt().coerceIn(30, 110) else null)
        if (zooming) {
            if (zoomSmoothBefore == null) zoomSmoothBefore = options.smoothCamera
            if (ZoomModule.smooth) options.smoothCamera = true
        } else {
            zoomSmoothBefore?.let { options.smoothCamera = it }
            zoomSmoothBefore = null
        }

        damageTilt.apply(if (DamageTiltModule.enabled) DamageTiltModule.strength / 100.0 else null)

        val chat = ChatStylingModule.enabled
        chatOpacity.apply(if (chat) ChatStylingModule.textOpacity / 100.0 else null)
        chatBackground.apply(if (chat) ChatStylingModule.backgroundOpacity / 100.0 else null)
        chatScale.apply(if (chat) ChatStylingModule.scale / 100.0 else null)
        chatWidth.apply(if (chat) ChatStylingModule.width / 100.0 else null)
        chatSpacing.apply(if (chat) ChatStylingModule.lineSpacing / 100.0 else null)

        // preset 0 is the automatic scale, which vanilla also stores as 0
        if (guiScale.apply(if (GuiScaleModule.enabled) GuiScaleModule.preset.coerceIn(0, 4) else null)) {
            //? if >= 26.1 {
            mc.resizeGui()
            //?} else
            //mc.resizeDisplay()
        }

        val background = MenuBackgroundModule.enabled
        val noBlur = InventoryModule.enabled && InventoryModule.noBlur && screen is AbstractContainerScreen<*>
        menuBlur.apply(
            when {
                noBlur -> 0
                background -> MenuBackgroundModule.blur.toInt().coerceIn(0, 10)
                else -> null
            }
        )
        panoramaSpeed.apply(if (background) MenuBackgroundModule.panoramaSpeed / 100.0 else null)
        darkLoading.apply(if (background) MenuBackgroundModule.darkLoading else null)
        hideSplash.apply(if (MainMenuModule.enabled) MainMenuModule.hideSplash else null)

        tickMore(player, screen)

        val hotbar = HotbarModule.enabled
        claim(VanillaHudElement.SCOREBOARD, ScoreboardModule.enabled && ScoreboardModule.hide)
        claim(VanillaHudElement.HELD_ITEM_NAME, hotbar && HotbarModule.hideItemName)
        claim(VanillaHudElement.ACTION_BAR, hotbar && HotbarModule.hideActionBar)
        claim(VanillaHudElement.STATUS_EFFECTS, hotbar && HotbarModule.hideEffects)
        claim(VanillaHudElement.VIGNETTE, hotbar && HotbarModule.hideVignette)

        val crosshair = CrosshairModule.enabled
        if (crosshair && crosshairClaim == null) {
            crosshairClaim = VanillaHud.interceptCrosshair(this, ::drawCrosshair)
        } else if (!crosshair) {
            crosshairClaim?.close()
            crosshairClaim = null
        }
    }

    private fun tickMore(player: LocalPlayer?, screen: Any?) {
        if (player != null) {
            val dx = player.x - lastX
            val dz = player.z - lastZ
            RotoState.speed = kotlin.math.sqrt(dx * dx + dz * dz) * 20.0
            lastX = player.x
            lastZ = player.z
        } else {
            RotoState.speed = 0.0
        }

        val bright = FullbrightModule.enabled
        gamma.apply(if (bright) FullbrightModule.gamma / 100.0 else null)
        if (bright && FullbrightModule.nightVision && player != null) {
            // only added on this client, and only tracked as ours when the player did not already have it
            if (!player.hasEffect(MobEffects.NIGHT_VISION)) {
                player.addEffect(MobEffectInstance(MobEffects.NIGHT_VISION, MobEffectInstance.INFINITE_DURATION, 0, false, false, false))
                nightVisionOurs = true
            }
        } else if (nightVisionOurs) {
            player?.removeEffect(MobEffects.NIGHT_VISION)
            nightVisionOurs = false
        }

        sneakToggle.apply(if (ToggleSneakModule.enabled) true else null)
        fovEffects.apply(if (StaticFovModule.enabled) StaticFovModule.effects / 100.0 else null)
        bobbing.apply(if (ViewBobbingModule.enabled) ViewBobbingModule.bobbing else null)
        val performance = PerformanceModule.enabled
        entityShadows.apply(if (performance && PerformanceModule.noShadows) false else null)
        clouds.apply(if (performance && PerformanceModule.noClouds) CloudStatus.OFF else null)

        if (AutoRespawnModule.enabled && screen is DeathScreen && player != null) {
            // respawns once per death, the screen closes itself when the server answers
            if (deathTicks++ == AutoRespawnModule.delay.toInt()) player.respawn()
        } else {
            deathTicks = 0
        }
    }

    private fun claim(element: VanillaHudElement, hidden: Boolean) {
        if (hidden) {
            if (element !in claims) claims[element] = VanillaHud.hide(element, this)
        } else {
            claims.remove(element)?.close()
        }
    }

    private fun drawCrosshair(graphics: GuiGraphicsExtractor, vanillaVisible: Boolean): Boolean {
        if (!vanillaVisible) return true
        val hit = RotoState.lastHit
        val flashing = HitIndicatorModule.enabled && HitIndicatorModule.crosshairFlash && hit != null &&
            System.currentTimeMillis() - hit.time < HitIndicatorModule.flashTime.toLong()
        val rgb = if (flashing) 0xFF2020 else CrosshairModule.COLORS[CrosshairModule.color.coerceIn(0, CrosshairModule.COLORS.lastIndex)]
        val alpha = (CrosshairModule.opacity.coerceIn(0f, 100f) * 2.55f).toInt()
        val color = (alpha shl 24) or rgb
        val black = alpha shl 24

        val cx = graphics.guiWidth() / 2
        val cy = graphics.guiHeight() / 2
        val thickness = CrosshairModule.thickness.toInt().coerceAtLeast(1)
        val length = CrosshairModule.length.toInt()
        val gap = CrosshairModule.gap.toInt()
        val near = thickness / 2
        val far = thickness - near

        fun outline(x1: Int, y1: Int, x2: Int, y2: Int) {
            if (CrosshairModule.outline) graphics.fill(x1 - 1, y1 - 1, x2 + 1, y2 + 1, black)
        }

        val bars = ArrayList<IntArray>(5)
        if (length > 0) {
            bars.add(intArrayOf(cx - gap - length, cy - near, cx - gap, cy + far))
            bars.add(intArrayOf(cx + gap, cy - near, cx + gap + length, cy + far))
            bars.add(intArrayOf(cx - near, cy - gap - length, cx + far, cy - gap))
            bars.add(intArrayOf(cx - near, cy + gap, cx + far, cy + gap + length))
        }
        if (CrosshairModule.dot || length == 0) bars.add(intArrayOf(cx - near, cy - near, cx + far, cy + far))
        // every outline first so none of them covers a bar
        bars.forEach { outline(it[0], it[1], it[2], it[3]) }
        bars.forEach { graphics.fill(it[0], it[1], it[2], it[3], color) }
        return true
    }

    private fun styleMenu(screen: Screen) {
        val module = menus.firstOrNull { (type, _) -> type.isInstance(screen) }?.second ?: return
        if (!module.enabled) return
        //? if >= 26.1 {
        val widgets = Screens.getWidgets(screen)
        //?} else
        //val widgets = Screens.getButtons(screen)
        val alpha = module.buttonOpacity.coerceIn(0f, 100f) / 100f
        widgets.forEach { widget ->
            widget.setAlpha(alpha)
            if (keysOf(widget.message).any(module::isHidden)) widget.visible = false
        }
    }

    // an option button reads "name: value", so its own key is the first argument
    private fun keysOf(message: Component): List<String> {
        val contents = message.contents as? TranslatableContents ?: return emptyList()
        return listOf(contents.key) + contents.args.mapNotNull { ((it as? Component)?.contents as? TranslatableContents)?.key }
    }
}
//?}
