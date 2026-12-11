package com.xxsx.earth.forging.client;

import com.mojang.serialization.MapCodec;
import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.forging.ForgingState;
import com.xxsx.earth.forging.ForgingMetallurgy;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Dynamic MC 26.1.2 {@link ItemTintSource} that renders forged billets and weapon blades
 * in their real physical alloy metallic hue blended with incandescent forging heat glow.
 */
public final class AlloyTintSource implements ItemTintSource {

    public static final AlloyTintSource INSTANCE = new AlloyTintSource();
    public static final MapCodec<AlloyTintSource> MAP_CODEC = MapCodec.unit(INSTANCE);

    private AlloyTintSource() {}

    @Override
    public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity) {
        ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
        return ForgingMetallurgy.computeAlloyTintArgb(fs);
    }

    @Override
    public MapCodec<? extends ItemTintSource> type() {
        return MAP_CODEC;
    }
}
