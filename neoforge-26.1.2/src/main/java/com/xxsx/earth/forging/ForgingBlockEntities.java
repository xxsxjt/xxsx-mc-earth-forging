package com.xxsx.earth.forging;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Persistent Forge Hearth BlockEntity (Earth: Forging v0.3.0).
 * Tracks remaining fuel ticks so hearths consume fuel over time instead of burning infinitely.
 */
public final class ForgingBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, EarthForging.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ForgeHearthBlockEntity>> FORGE_HEARTH_BE =
            BLOCK_ENTITY_TYPES.register("forge_hearth", () -> new BlockEntityType<>(
                    ForgeHearthBlockEntity::new, EarthForging.FORGE_HEARTH.get()));

    private ForgingBlockEntities() {}

    public static final class ForgeHearthBlockEntity extends BlockEntity {
        private int fuelTicks;

        public ForgeHearthBlockEntity(BlockPos pos, BlockState state) {
            super(FORGE_HEARTH_BE.get(), pos, state);
        }

        public int fuelTicks() { return fuelTicks; }

        public void consumeFuelTicks(int ticks) {
            this.fuelTicks = Math.max(0, this.fuelTicks - Math.max(0, ticks));
            setChanged();
        }

        public void addFuelTicks(int ticks) {
            this.fuelTicks = Math.min(24000, this.fuelTicks + Math.max(0, ticks));
            setChanged();
        }

        public static void serverTick(Level level, BlockPos pos, BlockState state, ForgeHearthBlockEntity be) {
            int heat = state.getValue(ForgeHearthBlock.HEAT_LEVEL);
            if (heat <= 0) return;
            if (be.fuelTicks > 0) {
                be.fuelTicks--;
                if (level instanceof ServerLevel sl && be.fuelTicks % 30 == 0) {
                    sl.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 2, 0.2, 0.08, 0.2, 0.01);
                }
                if (be.fuelTicks == 0) {
                    int nextHeat = Math.max(0, heat - 1);
                    level.setBlock(pos, state.setValue(ForgeHearthBlock.HEAT_LEVEL, nextHeat), 3);
                    if (nextHeat > 0) {
                        be.fuelTicks = 1200;
                    }
                }
                be.setChanged();
            }
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            output.putInt("fuel_ticks", fuelTicks);
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            fuelTicks = Math.max(0, input.getIntOr("fuel_ticks", 0));
        }
    }
}
