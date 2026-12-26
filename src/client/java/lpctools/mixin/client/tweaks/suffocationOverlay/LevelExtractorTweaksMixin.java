package lpctools.mixin.client.tweaks.suffocationOverlay;

import lpctools.tweaks.TweakConfigs;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelExtractor.class)
public abstract class LevelExtractorTweaksMixin {
    @Inject(
        method = "getViewBlockingState(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/client/renderer/culling/Frustum;)Lnet/minecraft/world/level/block/state/BlockState;",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void tweaks$disableSuffocationOverlay(
        LocalPlayer player,
        Frustum frustum,
        CallbackInfoReturnable<BlockState> cir
    ) {
        if (TweakConfigs.disableSuffocationOverlay.getAsBoolean()) {
            cir.setReturnValue(null);
        }
    }
}
