package dev.unn.aio.mixin;

import dev.unn.aio.Config;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Client-only fullbright: force the lightmap lookup to full brightness without adding a potion effect. */
@Mixin(Lightmap.class)
public abstract class LightmapMixin {
    @Inject(method = "getBrightness", at = @At("HEAD"), cancellable = true)
    private static void aio$fullbright(DimensionType dimensionType, int lightLevel,
                                       CallbackInfoReturnable<Float> cir) {
        if (Config.get().fullbright) cir.setReturnValue(1.0F);
    }
}
