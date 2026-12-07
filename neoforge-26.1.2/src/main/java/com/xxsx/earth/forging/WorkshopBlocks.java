package com.xxsx.earth.forging;

import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.forging.ForgingState;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class WorkshopBlocks {

    public static final int HOT_FORGE_MIN_TEMP_K = 1050;
    public static final int GRINDSTONE_MAX_TEMP_K = 420;
    public static final int BELLOWS_FUEL_DRAIN_TICKS = 120;

    private WorkshopBlocks() {}

    public static boolean canHotForge(ForgingState state) {
        return state != null && state.temperatureK() >= HOT_FORGE_MIN_TEMP_K;
    }

    public static boolean canGrindStress(ForgingState state) {
        return state != null && state.quenched() && state.temperatureK() <= GRINDSTONE_MAX_TEMP_K;
    }

    public static final class BellowsBlock extends Block {
        public BellowsBlock(Properties props) { super(props); }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos adj = pos.relative(dir);
                BlockState adjState = level.getBlockState(adj);
                if (adjState.is(EarthForging.FORGE_HEARTH.get())) {
                    int heat = adjState.getValue(ForgeHearthBlock.HEAT_LEVEL);
                    if (heat < 1) {
                        player.sendOverlayMessage(Component.translatable("message.earth_forging.bellows_need_lit_hearth"));
                        return InteractionResult.CONSUME;
                    }
                    int next = Math.min(3, heat + 1);
                    level.setBlock(adj, adjState.setValue(ForgeHearthBlock.HEAT_LEVEL, next), Block.UPDATE_ALL);
                    if (level.getBlockEntity(adj) instanceof ForgingBlockEntities.ForgeHearthBlockEntity hbe) {
                        hbe.consumeFuelTicks(BELLOWS_FUEL_DRAIN_TICKS);
                    }
                    playFx(level, adj, SoundEvents.BREEZE_IDLE_AIR, ParticleTypes.FLAME);
                    player.sendOverlayMessage(Component.translatable("message.earth_forging.bellows_stoked",
                            next, ForgingDisciplineMath.hearthTemperatureK(next)));
                    return InteractionResult.SUCCESS;
                }
            }
            player.sendOverlayMessage(Component.translatable("message.earth_forging.bellows_no_hearth"));
            return InteractionResult.CONSUME;
        }
    }

    public static final class SmithingAnvilStationBlock extends Block {
        public SmithingAnvilStationBlock(Properties props) { super(props); }

        @Override
        protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            ItemStack offhand = player.getOffhandItem();

            if (stack.is(EarthForging.ALLOY_BILLET.get()) && offhand.is(EarthForging.FLUX_POWDER.get())) {
                ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
                if (!canHotForge(fs)) {
                    player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_too_cold", HOT_FORGE_MIN_TEMP_K));
                    return InteractionResult.CONSUME;
                }
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                    offhand.shrink(1);
                }
                ItemStack damascus = new ItemStack(EarthForging.DAMASCUS_BILLET.get(), 1);
                Map<String, Integer> alloy = !fs.alloyPermille().isEmpty() ? fs.alloyPermille() : Map.of("fe", 982, "c", 18);
                damascus.set(EarthCoreComponents.FORGING_STATE.get(), new ForgingState(
                        alloy,
                        Math.max(950, fs.temperatureK() - 60),
                        fs.spineStrikes() + 2,
                        fs.edgeStrikes() + 2,
                        fs.tipStrikes() + 1,
                        false,
                        "none",
                        0,
                        false,
                        fs.temperCycles(),
                        Math.min(1000, fs.structuralStress() + 90),
                        fs.foldingCount() + 4
                ));
                if (!player.getInventory().add(damascus)) player.drop(damascus, false);
                playFx(level, pos, SoundEvents.ANVIL_USE, ParticleTypes.FLAME);
                player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_damascus_folded"));
                return InteractionResult.SUCCESS;
            }

            if (stack.is(EarthForging.DAMASCUS_BILLET.get()) && offhand.is(EarthForging.FORGING_HAMMER.get())) {
                ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
                if (!canHotForge(fs)) {
                    player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_too_cold", HOT_FORGE_MIN_TEMP_K));
                    return InteractionResult.CONSUME;
                }
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                    offhand.hurtAndBreak(4, player, EquipmentSlot.OFFHAND);
                }
                boolean warPick = player.isShiftKeyDown();
                ItemStack weapon = new ItemStack(warPick ? EarthForging.DAMASCUS_WAR_PICK.get() : EarthForging.DAMASCUS_LONGSWORD.get(), 1);
                Map<String, Integer> alloy = !fs.alloyPermille().isEmpty() ? fs.alloyPermille() : Map.of("fe", 982, "c", 18);
                weapon.set(EarthCoreComponents.FORGING_STATE.get(), new ForgingState(
                        alloy,
                        Math.max(900, fs.temperatureK() - 120),
                        fs.spineStrikes() + 4,
                        fs.edgeStrikes() + 6,
                        fs.tipStrikes() + 3,
                        false,
                        "none",
                        0,
                        false,
                        fs.temperCycles(),
                        Math.min(1000, fs.structuralStress() + 160),
                        Math.max(4, fs.foldingCount() + 2)
                ));
                if (!player.getInventory().add(weapon)) player.drop(weapon, false);
                playFx(level, pos, SoundEvents.ANVIL_USE, ParticleTypes.LAVA);
                player.sendOverlayMessage(Component.translatable(
                        warPick ? "message.earth_forging.anvil_forged_war_pick" : "message.earth_forging.anvil_forged_longsword"));
                return InteractionResult.SUCCESS;
            }

            if ((stack.is(EarthForging.DAMASCUS_LONGSWORD.get()) || stack.is(EarthForging.DAMASCUS_WAR_PICK.get()))
                    && offhand.is(EarthForging.MASTERWORK_POMMEL.get())) {
                ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
                if (fs == null || !fs.quenched()) {
                    player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_pommel_need_quench"));
                    return InteractionResult.CONSUME;
                }
                if (!player.getAbilities().instabuild) {
                    offhand.shrink(1);
                }
                ForgingState balanced = new ForgingState(
                        fs.alloyPermille(),
                        fs.temperatureK(),
                        fs.spineStrikes() + 1,
                        fs.edgeStrikes(),
                        fs.tipStrikes(),
                        fs.quenched(),
                        fs.quenchMedium(),
                        fs.quenchSpiritPpm(),
                        fs.tempered(),
                        fs.temperCycles(),
                        Math.max(0, fs.structuralStress() - 100),
                        fs.foldingCount()
                );
                stack.set(EarthCoreComponents.FORGING_STATE.get(), balanced);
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
            ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
            if (stack.isEmpty() || !canGrindStress(fs)) {
                player.sendOverlayMessage(Component.translatable("message.earth_forging.grindstone_need_quenched", GRINDSTONE_MAX_TEMP_K));
                return InteractionResult.CONSUME;
            }
            ForgingState honed = new ForgingState(
                    fs.alloyPermille(),
                    Math.max(293, fs.temperatureK() - 30),
                    fs.spineStrikes(),
                    fs.edgeStrikes() + 1,
                    fs.tipStrikes() + 1,
                    fs.quenched(),
                    fs.quenchMedium(),
                    fs.quenchSpiritPpm(),
                    true,
                    fs.temperCycles(),
                    Math.max(0, fs.structuralStress() - 150),
                    fs.foldingCount()
            );
            stack.set(EarthCoreComponents.FORGING_STATE.get(), honed);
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
