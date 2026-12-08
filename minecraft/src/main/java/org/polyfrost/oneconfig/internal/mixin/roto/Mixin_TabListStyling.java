package org.polyfrost.oneconfig.internal.mixin.roto;

//? if > 1.8.9 {
import net.minecraft.client.gui.components.PlayerTabOverlay;
import org.polyfrost.oneconfig.internal.roto.RotoHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerTabOverlay.class)
public class Mixin_TabListStyling {

    @Inject(method = "setHeader", at = @At("HEAD"), cancellable = true)
    private void roto$hideHeader(CallbackInfo ci) {
        if (RotoHooks.hideTabHeader()) ci.cancel();
    }

    @Inject(method = "setFooter", at = @At("HEAD"), cancellable = true)
    private void roto$hideFooter(CallbackInfo ci) {
        if (RotoHooks.hideTabFooter()) ci.cancel();
    }

}
//?}
