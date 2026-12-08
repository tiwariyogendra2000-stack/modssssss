package org.polyfrost.oneconfig.internal.mixin.roto;

//? if > 1.8.9 {
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.polyfrost.oneconfig.internal.roto.RotoHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BossHealthOverlay.class)
public class Mixin_BossBarStyling {

    //? if >= 26.1 {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    //?} else {
    /*@Inject(method = "render", at = @At("HEAD"), cancellable = true)
    *///?}
    private void roto$hideBossBars(CallbackInfo ci) {
        if (RotoHooks.hideBossBar()) ci.cancel();
    }

}
//?}
