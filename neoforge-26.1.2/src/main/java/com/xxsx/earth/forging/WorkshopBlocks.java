package com.xxsx.earth.forging;

import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.forging.ForgingState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Expanded Stage 7 Master Workshop blocks for Earth: Forging v0.2.0.
 */
public final class WorkshopBlocks {
    private WorkshopBlocks() {}

    public static final class BellowsBlock extends Block {
        public BellowsBlock(Properties props) { super(props); }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            int boosted = 0;
            int peakTempK = 293;
            for (Direction d : Direction.values()) {
                BlockPos np = pos.relative(d);
                BlockState ns = level.getBlockState(np);
                if (ns.getBlock() instanceof ForgeHearthBlock) {
                    int cur = ns.getValue(ForgeHearthBlock.HEAT_LEVEL);
                    int next = cur == 0 ? 1 : Math.min(3, cur + 1);
                    level.setBlock(np, ns.setValue(ForgeHearthBlock.HEAT_LEVEL, next), 3);
                    peakTempK = Math.max(peakTempK, ForgingDisciplineMath.hearthTemperatureK(next));
                    boosted++;
                    if (level instanceof ServerLevel sl) {
                        sl.sendParticles(ParticleTypes.FLAME, np.getX() + 0.5, np.getY() + 1.05, np.getZ() + 0.5, 14, 0.25, 0.2, 0.25, 0.04);
                    }
                }
            }
            level.playSound(null, pos, SoundEvents.BLAZE_SHOOT, SoundSource.BLOCKS, 0.55f, 1.35f);
            if (boosted > 0) {
                player.sendOverlayMessage(Component.translatable("message.earth_forging.bellows_boosted", boosted, peakTempK - 273));
            } else {
                player.sendOverlayMessage(Component.translatable("message.earth_forging.bellows_no_hearth"));
            }
            return InteractionResult.SUCCESS;
        }
    }

    public static final class SmithingAnvilStationBlock extends Block {
        public SmithingAnvilStationBlock(Properties props) { super(props); }

        @Override
        protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            ItemStack offhand = player.getOffhandItem();
            if (stack.is(EarthForging.ALLOY_BILLET.get())
                    && (offhand.is(EarthForging.FLUX_POWDER.get()) || offhand.is(Items.COAL) || offhand.is(Items.CHARCOAL))) {
                stack.shrink(1);
                offhand.shrink(1);
                ItemStack damascus = new ItemStack(EarthForging.DAMASCUS_BILLET.get(), 1);
                if (!player.getInventory().add(damascus)) player.drop(damascus, false);
                playFx(level, pos, SoundEvents.ANVIL_USE, ParticleTypes.LAVA);
                player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_damascus_forged"));
                return InteractionResult.SUCCESS;
            }
            if (offhand.is(EarthForging.MASTERWORK_POMMEL.get()) && !stack.isEmpty() && stack.isDamageableItem()) {
                offhand.shrink(1);
                stack.setDamageValue(0);
                ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
                if (fs != null) {
                    ForgingState upgraded = new ForgingState(
                            fs.alloyPermille(),
                            fs.temperatureK(),
                            fs.spineStrikes() + 2,
                            fs.edgeStrikes() + 3,
                            fs.tipStrikes() + 2,
                            fs.quenched(),
                            fs.quenchMedium(),
                            fs.quenchSpiritPpm(),
                            true,
                            fs.temperCycles() + 1,
                            Math.max(0, fs.structuralStress() - 250),
                            fs.foldingCount() + 2
                    );
                    stack.set(EarthCoreComponents.FORGING_STATE.get(), upgraded);
                }
                playFx(level, pos, SoundEvents.ANVIL_USE, ParticleTypes.CRIT);
                player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_pommel_balanced"));
                return InteractionResult.SUCCESS;
            }
            player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_station_hint"));
            return InteractionResult.CONSUME;
        }
    }

    public static final class GrindstoneWheelBlock extends Block {
        public GrindstoneWheelBlock(Properties props) { super(props); }

        @Override
        protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            if (stack.isEmpty() || !stack.isDamageableItem()) {
                player.sendOverlayMessage(Component.translatable("message.earth_forging.grindstone_hint"));
                return InteractionResult.CONSUME;
            }
            int repaired = Math.max(0, stack.getDamageValue() - Math.max(12, stack.getMaxDamage() / 6));
            stack.setDamageValue(repaired);
            ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs != null) {
                ForgingState honed = new ForgingState(
                        fs.alloyPermille(),
                        Math.max(293, fs.temperatureK() - 80),
                        fs.spineStrikes(),
                        fs.edgeStrikes() + 2,
                        fs.tipStrikes() + 2,
                        fs.quenched(),
                        fs.quenchMedium(),
                        fs.quenchSpiritPpm(),
                        true,
                        fs.temperCycles() + 1,
                        Math.max(0, fs.structuralStress() - 200),
                        fs.foldingCount()
                );
                stack.set(EarthCoreComponents.FORGING_STATE.get(), honed);
            }
            playFx(level, pos, SoundEvents.GRINDSTONE_USE, ParticleTypes.CRIT);
            player.sendOverlayMessage(Component.translatable("message.earth_forging.grindstone_honed"));
            return InteractionResult.SUCCESS;
        }
    }

    static void playFx(Level level, BlockPos pos, net.minecraft.sounds.SoundEvent sound,
                       net.minecraft.core.particles.SimpleParticleType particle) {
        level.playSound(null, pos, sound, SoundSource.BLOCKS, 0.85f, 1.05f);
        if (level instanceof ServerLevel sl) {
            sl.sendParticles(particle, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 10, 0.25, 0.15, 0.25, 0.04);
        }
    }
}
