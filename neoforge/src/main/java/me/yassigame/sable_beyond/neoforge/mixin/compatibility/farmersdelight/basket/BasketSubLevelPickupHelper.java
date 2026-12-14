package me.yassigame.sable_beyond.neoforge.mixinhelper.compatibility.farmersdelight.basket;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import vectorwing.farmersdelight.common.block.BasketBlock;
import vectorwing.farmersdelight.common.block.entity.BasketBlockEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Lets a Farmer's Delight Basket that sits on a Sable sub-level collect {@link ItemEntity}s.
 *
 * <p>Sable does not create a second {@link Level} for a sub-level. The sub-level's blocks live in the
 * parent level's "plot grid" (far away, in plot coordinates), while dropped items live at their real
 * world position. Vanilla Basket code searches the plot-space box, so it never sees them.
 *
 * <p>Flow: local pickup zones (plot space) -> world-space broad-phase box -> candidate items in the
 * parent level -> item position transformed back to sub-level local space -> exact test against the
 * local zones. Cooldown, redstone lock (ENABLED), "is full" and insertion all stay in FD's own code
 * ({@code tryTransfer} / {@code collectItem}).
 */
public final class BasketSubLevelPickupHelper {
    private BasketSubLevelPickupHelper() {}

    /** Called at the tail of {@code BasketBlockEntity.pushItemsTick}, after vanilla has ticked the cooldown. */
    public static void tick(final Level level, final BlockState state, final BasketBlockEntity basket) {
        if (level.isClientSide) {
            return;
        }

        // 1) Not on a sub-level -> leave vanilla behaviour completely alone.
        final SubLevelAccess subLevel = Sable.HELPER.getContaining(basket);
        if (subLevel == null) {
            return;
        }

        // 2) Vanilla may already have collected something this tick (cooldown is then > 0).
        if (basket.isOnCooldown()) {
            return;
        }

        final int facing = state.getValue(BasketBlock.FACING).get3DDataValue();
        final Pose3dc pose = subLevel.logicalPose();

        // tryTransfer() checks: server side, not on cooldown, BasketBlock.ENABLED, not full,
        // and sets cooldown 8 + setChanged() when the supplier returns true.
        basket.tryTransfer(() -> collect(level, basket, facing, pose));
    }

    private static boolean collect(final Level level, final BasketBlockEntity basket, final int facing, final Pose3dc pose) {
        final BlockPos pos = basket.getBlockPos();

        // Local (plot space) pickup zones: hollow bowl + the block in front of FACING.
        final List<AABB> localZones = new ArrayList<>();
        basket.getFacingCollectionArea(facing).toAabbs()
                .forEach(box -> localZones.add(box.move(pos.getX(), pos.getY(), pos.getZ())));
        if (localZones.isEmpty()) {
            return false;
        }

        // Broad phase: world-space AABB enclosing every transformed zone corner.
        final AABB worldBounds = toWorldBounds(localZones, pose);
        final List<ItemEntity> candidates =
                level.getEntitiesOfClass(ItemEntity.class, worldBounds, EntitySelector.ENTITY_STILL_ALIVE);
        if (candidates.isEmpty()) {
            return false;
        }

        // Narrow phase in sub-level local space (correct for rotated / tilted contraptions).
        final Vector3dc scale = pose.scale();
        for (final ItemEntity item : candidates) {
            final AABB itemBox = item.getBoundingBox();
            final Vec3 center = itemBox.getCenter();
            final Vector3d local = pose.transformPositionInverse(new Vector3d(center.x, center.y, center.z), new Vector3d());

            final double hx = itemBox.getXsize() * 0.5 / Math.abs(scale.x());
            final double hy = itemBox.getYsize() * 0.5 / Math.abs(scale.y());
            final double hz = itemBox.getZsize() * 0.5 / Math.abs(scale.z());
            final AABB localItemBox = new AABB(
                    local.x - hx, local.y - hy, local.z - hz,
                    local.x + hx, local.y + hy, local.z + hz);

            if (!touchesAny(localZones, localItemBox)) {
                continue;
            }
            // Same as vanilla Basket#collectItems: stop after the first item fully taken.
            if (basket.collectItem(item)) {
                return true;
            }
        }
        return false;
    }

    private static boolean touchesAny(final List<AABB> zones, final AABB box) {
        for (final AABB zone : zones) {
            if (zone.intersects(box)) {
                return true;
            }
        }
        return false;
    }

    private static AABB toWorldBounds(final List<AABB> localZones, final Pose3dc pose) {
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        final Vector3d corner = new Vector3d();
        final Vector3d world = new Vector3d();

        for (final AABB zone : localZones) {
            for (int i = 0; i < 8; i++) {
                corner.set(
                        (i & 1) == 0 ? zone.minX : zone.maxX,
                        (i & 2) == 0 ? zone.minY : zone.maxY,
                        (i & 4) == 0 ? zone.minZ : zone.maxZ);
                pose.transformPosition(corner, world);
                minX = Math.min(minX, world.x);
                minY = Math.min(minY, world.y);
                minZ = Math.min(minZ, world.z);
                maxX = Math.max(maxX, world.x);
                maxY = Math.max(maxY, world.y);
                maxZ = Math.max(maxZ, world.z);
            }
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }
}
