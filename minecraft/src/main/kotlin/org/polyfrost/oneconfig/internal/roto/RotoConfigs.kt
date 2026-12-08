package org.polyfrost.oneconfig.internal.roto

//? if > 1.8.9 {
import org.polyfrost.oneconfig.api.config.v1.KtConfig
import org.polyfrost.oneconfig.api.hud.v1.HudManager

// PvP & HUD

object ToggleSprintModule : KtConfig("roto-toggle-sprint", "Toggle Sprint", Category.COMBAT) {
    var enabled by masterToggle(false)
    var mode by dropdown(arrayOf("Always sprint", "Sprint key toggles"), 0, "Mode", "Always sprint keeps you sprinting, the other makes the sprint key a toggle.")

    /** Whether sprinting is currently being held for the player */
    @JvmStatic
    var active = false
}

object CrosshairModule : KtConfig("roto-crosshair", "Crosshair Editor", Category.COMBAT) {
    val COLORS = intArrayOf(0xFFFFFF, 0xFF3B3B, 0x3BFF5E, 0x3B9DFF, 0xFFE83B, 0x3BFFF2, 0xFF3BEB, 0x000000)

    var enabled by masterToggle(false)
    var color by dropdown(arrayOf("White", "Red", "Green", "Blue", "Yellow", "Cyan", "Magenta", "Black"), 0, "Color")
    var opacity by slider("Opacity", 100f, min = 10f, max = 100f, unit = "%")
    var length by slider("Length", 4f, min = 0f, max = 20f)
    var gap by slider("Gap", 2f, min = 0f, max = 20f)
    var thickness by slider("Thickness", 1f, min = 1f, max = 6f)
    var dot by switch("Center dot", false)
    var outline by switch("Outline", false, description = "Draws a black outline around the crosshair.")
}

object ZoomModule : KtConfig("roto-zoom", "Zoom", Category.COMBAT) {
    var enabled by masterToggle(true)
    var fov by slider("Zoom FOV", 30f, min = 30f, max = 70f, description = "Field of view while the Zoom key is held. Rebind the key on the Keybinds page.")
    var smooth by switch("Smooth camera", true, description = "Uses the cinematic camera while zoomed.")
}

object HitIndicatorModule : KtConfig("roto-hit-indicator", "Hit Indicator", Category.COMBAT) {
    var enabled by masterToggle(true)
    var crosshairFlash by switch("Flash crosshair", true, description = "Turns the Crosshair Editor crosshair red for a moment when you hit something.")
    var flashTime by slider("Flash time", 250f, min = 50f, max = 1000f, step = 50f, unit = "ms")
}

object DamageTiltModule : KtConfig("roto-damage-tilt", "Damage Tilt Control", Category.COMBAT) {
    var enabled by masterToggle(false)
    var strength by slider("Tilt strength", 0f, min = 0f, max = 100f, unit = "%", description = "How much the camera shakes when you take damage.")
}

// Chat & Interface

object ChatTimestampsModule : KtConfig("roto-chat-timestamps", "Chat Timestamps", Category.QOL) {
    var enabled by masterToggle(false)
    var format by text("Format", "HH:mm", description = "A date and time pattern, such as HH:mm:ss or hh:mm a.")
    var brackets by switch("Brackets", true)
}

object ChatStylingModule : KtConfig("roto-chat-styling", "Chat Styling", Category.VISUALS) {
    var enabled by masterToggle(false)
    var textOpacity by slider("Text opacity", 100f, min = 10f, max = 100f, unit = "%")
    var backgroundOpacity by slider("Background opacity", 50f, min = 0f, max = 100f, unit = "%")
    var scale by slider("Scale", 100f, min = 10f, max = 100f, unit = "%")
    var width by slider("Width", 100f, min = 10f, max = 100f, unit = "%")
    var lineSpacing by slider("Line spacing", 0f, min = 0f, max = 100f, unit = "%")
}

object TabListModule : KtConfig("roto-tab-list", "Tab List Styling", Category.VISUALS) {
    var enabled by masterToggle(false)
    var hideHeader by switch("Hide header", true, description = "Applies to headers the server sends from now on.")
    var hideFooter by switch("Hide footer", true, description = "Applies to footers the server sends from now on.")
}

object ScoreboardModule : KtConfig("roto-scoreboard", "Scoreboard Styling", Category.VISUALS) {
    var enabled by masterToggle(false)
    var hide by switch("Hide scoreboard", true)
}

object BossBarModule : KtConfig("roto-boss-bar", "Boss Bar Styling", Category.VISUALS) {
    var enabled by masterToggle(false)
    var hide by switch("Hide boss bars", true)
}

object HotbarModule : KtConfig("roto-hotbar", "Hotbar Styling", Category.VISUALS) {
    var enabled by masterToggle(false)
    var hideItemName by switch("Hide held item name", false)
    var hideActionBar by switch("Hide action bar text", false)
    var hideEffects by switch("Hide status effect icons", false, description = "Useful together with the Potion HUD.")
    var hideVignette by switch("Hide vignette", false)
}

object InventoryModule : KtConfig("roto-inventory", "Inventory Styling", Category.VISUALS) {
    var enabled by masterToggle(false)
    var noBlur by switch("No background blur", true, description = "Removes the blur behind inventories and containers.")
}

object GuiScaleModule : KtConfig("roto-gui-scale", "GUI Scale Presets", Category.UTILITY) {
    var enabled by masterToggle(false)
    var preset by dropdown(arrayOf("Auto", "Small", "Normal", "Large", "Huge"), 2, "Preset")
}

// Menu Customization

/** A vanilla menu whose buttons can be faded or hidden, each hide switch naming the translation keys it covers */
abstract class MenuModule(id: String, title: String) : KtConfig("roto-menu-$id", title, Category.UTILITY) {
    var enabled by masterToggle(false)
    var buttonOpacity by slider("Button opacity", 100f, min = 20f, max = 100f, unit = "%")

    private val hides = ArrayList<Pair<() -> Boolean, Array<out String>>>()

    protected fun hides(setting: () -> Boolean, vararg keys: String) {
        hides.add(setting to keys)
    }

    fun isHidden(key: String): Boolean = hides.any { (on, keys) -> key in keys && on() }
}

object MainMenuModule : MenuModule("main", "Main Menu") {
    var hideRealms by switch("Hide Realms button", false)
    var hideSplash by switch("Hide splash text", false)

    init {
        hides(::hideRealms, "menu.online")
    }
}

object PauseMenuModule : MenuModule("pause", "Pause Menu") {
    var hideFeedback by switch("Hide feedback and bug report buttons", false)
    var hideReporting by switch("Hide player reporting", false)
    var hideLan by switch("Hide Open to LAN", false)
    var hideAdvancements by switch("Hide advancements and statistics", false)

    init {
        hides(::hideFeedback, "menu.sendFeedback", "menu.reportBugs", "menu.feedback", "menu.server_links")
        hides(::hideReporting, "menu.playerReporting")
        hides(::hideLan, "menu.shareToLan")
        hides(::hideAdvancements, "gui.advancements", "gui.stats")
    }
}

object OptionsMenuModule : MenuModule("options", "Options Menu") {
    var hideOnline by switch("Hide Online options", false)
    var hideTelemetry by switch("Hide Telemetry Data", false)
    var hideCredits by switch("Hide Credits & Attribution", false)

    init {
        hides(::hideOnline, "options.online")
        hides(::hideTelemetry, "options.telemetry")
        hides(::hideCredits, "options.credits_and_attribution")
    }
}

object ControlsMenuModule : MenuModule("controls", "Controls Menu") {
    var hideAutoJump by switch("Hide Auto-Jump", false)
    var hideOperatorTab by switch("Hide Operator Items Tab", false)

    init {
        hides(::hideAutoJump, "options.autoJump")
        hides(::hideOperatorTab, "options.operatorItemsTab")
    }
}

object MultiplayerMenuModule : MenuModule("multiplayer", "Multiplayer Menu") {
    var hideDirect by switch("Hide Direct Connection", false)
    var hideEdit by switch("Hide Edit and Delete", false)

    init {
        hides(::hideDirect, "selectServer.direct")
        hides(::hideEdit, "selectServer.edit", "selectServer.delete")
    }
}

object WorldSelectionModule : MenuModule("world-selection", "World Selection") {
    var hideRecreate by switch("Hide Re-Create", false)
    var hideDelete by switch("Hide Delete", false, description = "Guards against deleting a world by accident.")

    init {
        hides(::hideRecreate, "selectWorld.recreate")
        hides(::hideDelete, "selectWorld.delete")
    }
}

object CreateWorldModule : MenuModule("create-world", "Create World Screen") {
    var hideExperiments by switch("Hide Experiments", false)
    var hideDataPacks by switch("Hide Data Packs", false)

    init {
        hides(::hideExperiments, "selectWorld.experiments")
        hides(::hideDataPacks, "selectWorld.dataPacks")
    }
}

object ResourcePacksModule : MenuModule("resource-packs", "Resource Packs Screen") {
    var hideOpenFolder by switch("Hide Open Pack Folder", false)

    init {
        hides(::hideOpenFolder, "pack.openFolder")
    }
}

object MenuBackgroundModule : KtConfig("roto-menu-background", "Menu Background & Blur", Category.UTILITY) {
    var enabled by masterToggle(false)
    var blur by slider("Blur strength", 5f, min = 0f, max = 10f)
    var panoramaSpeed by slider("Panorama speed", 100f, min = 0f, max = 100f, unit = "%")
    var darkLoading by switch("Dark loading screen", false)
}

object HudEditorModule : KtConfig("roto-hud-editor", "HUD Editor", Category.HUD) {
    val open by button("Open HUD Editor", description = "Move, resize, add and remove every HUD element.", text = "Open") {
        HudManager.openEditor()
    }
}

// More modules

object FullbrightModule : KtConfig("roto-fullbright", "Fullbright", Category.VISUALS) {
    var enabled by masterToggle(false)
    var nightVision by switch("Night vision", true, description = "Lights up caves and nights fully, only on your screen.")
    var gamma by slider("Brightness", 100f, min = 0f, max = 100f, unit = "%")
}

object ToggleSneakModule : KtConfig("roto-toggle-sneak", "Toggle Sneak", Category.COMBAT) {
    var enabled by masterToggle(false)
    val about by info("How it works", "The sneak key switches sneaking on and off instead of having to be held.")
}

object StaticFovModule : KtConfig("roto-static-fov", "Static FOV", Category.COMBAT) {
    var enabled by masterToggle(false)
    var effects by slider("FOV effects", 0f, min = 0f, max = 100f, unit = "%", description = "How much sprinting, speed and bows change your field of view.")
}

object ViewBobbingModule : KtConfig("roto-view-bobbing", "View Bobbing", Category.VISUALS) {
    var enabled by masterToggle(false)
    var bobbing by switch("View bobbing", false, description = "Whether the camera sways while you walk.")
}

object PerformanceModule : KtConfig("roto-performance", "Performance Boost", Category.PERFORMANCE) {
    var enabled by masterToggle(false)
    var noShadows by switch("Disable entity shadows", true)
    var noClouds by switch("Disable clouds", true)
}

object AutoRespawnModule : KtConfig("roto-auto-respawn", "Auto Respawn", Category.QOL) {
    var enabled by masterToggle(false)
    var delay by slider("Delay", 10f, min = 0f, max = 100f, unit = " ticks", description = "How long the death screen stays before you respawn.")
}
//?}
