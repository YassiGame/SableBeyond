package me.yassigame.sable_beyond.neoforge.mixin.compatibility.farmersdelight.basket;

import me.yassigame.sable_beyond.neoforge.mixinhelper.compatibility.farmersdelight.basket.BasketSubLevelPickupHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vectorwing.farmersdelight.common.block.entity.BasketBlockEntity;

/**
 * Only applied when Farmer's Delight is loaded (see SableBeyondNeoForgeMixinPlugin).
 * Runs after vanilla's pushItemsTick, so cooldown ticking and the normal search are untouched.
 */
@Pseudo
@Mixin(BasketBlockEntity.class)
public abstract class BasketSubLevelPickup {
    @Inject(method = "pushItemsTick", at = @At("TAIL"))
    private static void sableBeyond$collectFromParentLevel(
            final Level level, final BlockPos pos, final BlockState state,
            final BasketBlockEntity blockEntity, final CallbackInfo ci) {
        BasketSubLevelPickupHelper.tick(level, state, blockEntity);
    }
}
