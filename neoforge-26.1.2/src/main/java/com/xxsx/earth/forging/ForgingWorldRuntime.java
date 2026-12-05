package com.xxsx.earth.forging;

import com.xxsx.earth.core.api.v1.EarthCoreApi;
import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.component.SolutionComposition;
import com.xxsx.earth.core.forging.ForgingCraftEngine;
import com.xxsx.earth.core.forging.StrikeZone;
import com.xxsx.earth.core.forging.ForgingState;
import com.xxsx.earth.core.matter.ItemSubstanceRegistry;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Active freeform forging gameplay loop owned exclusively by {@code earth_forging}:
 * <ul>
 *   <li>Heating &amp; tempering on {@link ForgeHearthBlock} and vanilla heat blocks</li>
 *   <li>Anvil alloy folding &amp; zone hammering enhanced by Forging Hammer and Smithing Tongs</li>
 *   <li>Plunge quenching in {@link QuenchTroughBlock} or natural/diffused world fluid blocks</li>
 *   <li>Whetstone honing &amp; stress polishing on cool quenched/tempered workpieces</li>
 * </ul>
 */
public final class ForgingWorldRuntime {
    private ForgingWorldRuntime() {}

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        if (held.isEmpty()) {
            return;
        }
        ForgingState existing = held.get(EarthCoreComponents.FORGING_STATE.get());
        boolean forgeableBlank = isForgeableBlank(held);
        if (!forgeableBlank && existing == null) {
            return;
        }

        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        boolean holdingTongs = player.getOffhandItem().is(EarthForging.SMITHING_TONGS.get());

        // 1. Plunge-quench directly into a filled Quench Trough
        if (state.is(EarthForging.QUENCH_TROUGH.get()) && existing != null && existing.isHotForQuench()) {
            QuenchTroughBlock.Medium medium = state.getValue(QuenchTroughBlock.MEDIUM);
            if (medium != QuenchTroughBlock.Medium.EMPTY) {
                if (level instanceof ServerLevel serverLevel) {
                    boolean isLava = medium == QuenchTroughBlock.Medium.LAVA;
                    SolutionComposition sol = ForgingDisciplineMath.solutionForTroughMedium(medium.getSerializedName());
                    performQuench(serverLevel, player, event.getHand(), held, existing, pos, sol, isLava);
                }
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return;
            }
        }

        // 2. Heat / temper on Forge Hearth (preferred) or vanilla heat sources
        int heatTemp = 0;
        double heatRate = 0.34D;
        if (state.is(EarthForging.FORGE_HEARTH.get())) {
            int heatLvl = state.getValue(ForgeHearthBlock.HEAT_LEVEL);
            heatTemp = ForgingDisciplineMath.hearthTemperatureK(heatLvl);
            heatRate = ForgingDisciplineMath.hearthHeatingRate(heatLvl, holdingTongs);
            if (heatLvl <= 0) {
                heatTemp = 0;
            }
        } else {
            heatTemp = resolveVanillaHeatSourceTempK(state);
            if (heatTemp > 0 && holdingTongs) {
                heatRate = 0.42D;
            }
        }
        if (heatTemp > 0) {
            if (level instanceof ServerLevel serverLevel) {
                ForgingState cur = existing != null ? existing : initialStateFor(held);
                boolean wasTempered = cur.tempered();
                boolean wasQuenched = cur.quenched();
                ForgingState next = EarthCoreApi.forgingCraft().heat(cur, heatTemp, heatRate);
                applyForgingState(player, event.getHand(), held, next);
                serverLevel.playSound(null, pos, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 0.7F, 1.15F);
                serverLevel.sendParticles(ParticleTypes.FLAME,
                        pos.getX() + 0.5D, pos.getY() + 0.98D, pos.getZ() + 0.5D,
                        7, 0.20D, 0.12D, 0.20D, 0.02D);
                if (player instanceof ServerPlayer sp) {
                    if (wasQuenched && !wasTempered && next.tempered()) {
                        serverLevel.sendParticles(ParticleTypes.WAX_OFF,
                                pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D,
                                10, 0.25D, 0.2D, 0.25D, 0.03D);
                        sp.sendSystemMessage(Component.translatable(
                                "msg.earth_core.forge.tempered",
                                next.temperatureK(), next.structuralStress()
                        ).withStyle(ChatFormatting.GOLD), true);
                    } else if (wasQuenched && !next.quenched()) {
                        sp.sendSystemMessage(Component.translatable(
                                "msg.earth_core.forge.annealed",
                                next.temperatureK()
                        ).withStyle(ChatFormatting.YELLOW), true);
                    } else {
                        ChatFormatting color = next.isHotForQuench() ? ChatFormatting.RED
                                : (next.isHotForForging() ? ChatFormatting.GOLD : ChatFormatting.YELLOW);
                        sp.sendSystemMessage(Component.translatable(
                                "msg.earth_core.forge.heated",
                                next.temperatureK(),
                                next.isHotForQuench()
                                        ? Component.translatable("msg.earth_core.forge.temp_quench_ready")
                                        : (next.isHotForForging()
                                                ? Component.translatable("msg.earth_core.forge.temp_forge_ready")
                                                : Component.translatable("msg.earth_core.forge.temp_warming"))
                        ).withStyle(color), true);
                    }
                }
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }

        // 3. Anvil: Alloy Folding, Whetstone Honing, or Zone Hammering
        if (isAnvilBlock(state)) {
            ItemStack offhand = player.getOffhandItem();
            // 3a. Whetstone honing in offhand
            if (offhand.is(EarthForging.WHETSTONE.get()) && existing != null) {
                if (level instanceof ServerLevel serverLevel) {
                    ForgingDisciplineMath.HoneOutcome honed = ForgingDisciplineMath.honeWithWhetstone(existing);
                    if (honed.accepted()) {
                        applyForgingState(player, event.getHand(), held, honed.nextState());
                        if (!player.getAbilities().instabuild && offhand.isDamageableItem()) {
                            offhand.hurtAndBreak(1, player, EquipmentSlot.OFFHAND);
                        }
                        serverLevel.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.85F, 1.25F);
                        serverLevel.sendParticles(ParticleTypes.CRIT,
                                pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D,
                                8, 0.2D, 0.1D, 0.2D, 0.04D);
                        if (player instanceof ServerPlayer sp) {
                            sp.sendSystemMessage(Component.translatable(
                                    honed.reasonKey(),
                                    honed.stressRemoved(),
                                    honed.nextState().edgeStrikes(),
                                    honed.nextState().structuralStress()
                            ).withStyle(ChatFormatting.GREEN), true);
                        }
                    } else if (player instanceof ServerPlayer sp) {
                        sp.sendSystemMessage(Component.translatable(honed.reasonKey())
                                .withStyle(ChatFormatting.YELLOW), true);
                    }
                }
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return;
            }

            Optional<ItemSubstanceRegistry.ItemSubstanceProfile> additiveOpt = lookupAdditive(offhand);
            boolean hasHammer = hasHammerAvailable(player);
            boolean shouldIntercept = forgeableBlank
                    || additiveOpt.isPresent()
                    || hasHammer
                    || (existing != null && (existing.temperatureK() >= 500 || player.isShiftKeyDown()));
            if (!shouldIntercept) {
                return; // Keep vanilla anvil GUI accessible for cool finished tools when not actively smithing
            }
            if (level instanceof ServerLevel serverLevel) {
                ForgingState cur = existing != null ? existing : initialStateFor(held);
                if (additiveOpt.isPresent()) {
                    ItemSubstanceRegistry.ItemSubstanceProfile addProfile = additiveOpt.get();
                    ForgingCraftEngine.FoldOutcome outcome = EarthCoreApi.forgingCraft().foldAdditive(
                            cur, addProfile.composition(), addProfile.forgeFoldPermille());
                    if (outcome.accepted()) {
                        applyForgingState(player, event.getHand(), held, outcome.nextState());
                        if (!player.getAbilities().instabuild) {
                            offhand.shrink(1);
                        }
                        serverLevel.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.85F, 1.15F);
                        serverLevel.sendParticles(ParticleTypes.LAVA,
                                pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D,
                                8, 0.18D, 0.12D, 0.18D, 0.04D);
                        if (player instanceof ServerPlayer sp) {
                            sp.sendSystemMessage(Component.translatable(
                                    "msg.earth_core.forge.folded",
                                    formatTopAlloy(outcome.nextState()),
                                    outcome.nextState().temperatureK()
                            ).withStyle(ChatFormatting.GOLD), true);
                        }
                    } else if (player instanceof ServerPlayer sp) {
                        serverLevel.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.45F, 1.55F);
                        sp.sendSystemMessage(Component.translatable(outcome.reasonKey(), cur.temperatureK())
                                .withStyle(ChatFormatting.RED), true);
                    }
                } else {
                    StrikeZone zone = pickStrikeZone(player, event.getHitVec());
                    ForgingCraftEngine.StrikeOutcome strike = EarthCoreApi.forgingCraft().strike(cur, zone);
                    ForgingState refined = ForgingDisciplineMath.refineStrikeWithTools(cur, strike, hasHammer, holdingTongs);
                    applyForgingState(player, event.getHand(), held, refined);
                    damageHammerIfPresent(player);
                    if (holdingTongs && !player.getAbilities().instabuild && offhand.isDamageableItem()
                            && serverLevel.getRandom().nextInt(3) == 0) {
                        offhand.hurtAndBreak(1, player, EquipmentSlot.OFFHAND);
                    }
                    float pitch = strike.coldWorked() || strike.crackedUntempered() ? 1.55F
                            : (cur.temperatureK() >= 900 ? 0.82F : 1.12F);
                    serverLevel.playSound(null, pos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.8F, pitch);
                    serverLevel.sendParticles(
                            strike.coldWorked() || strike.crackedUntempered() ? ParticleTypes.CRIT : ParticleTypes.FLAME,
                            pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D,
                            strike.coldWorked() ? 6 : 10, 0.22D, 0.12D, 0.22D, 0.04D);
                    if (player instanceof ServerPlayer sp) {
                        Component zoneName = Component.translatable("msg.earth_core.forge.zone." + zone.id());
                        if (strike.crackedUntempered()) {
                            sp.sendSystemMessage(Component.translatable(
                                    "msg.earth_core.forge.strike_untempered_crack",
                                    zoneName, refined.structuralStress()
                            ).withStyle(ChatFormatting.RED), true);
                        } else if (strike.coldWorked()) {
                            sp.sendSystemMessage(Component.translatable(
                                    "msg.earth_core.forge.strike_cold",
                                    zoneName, refined.temperatureK(), refined.structuralStress()
                            ).withStyle(ChatFormatting.YELLOW), true);
                        } else {
                            sp.sendSystemMessage(Component.translatable(
                                    "msg.earth_core.forge.strike_clean",
                                    zoneName,
                                    refined.spineStrikes(),
                                    refined.edgeStrikes(),
                                    refined.tipStrikes(),
                                    refined.temperatureK()
                            ).withStyle(ChatFormatting.AQUA), true);
                        }
                    }
                }
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    /**
     * Plunge-quench hot workpieces (>= 950 K) into natural/diffused world water/lava, OR
     * crouch-right-click with a Whetstone in offhand to hone a cool quenched blade anywhere.
     */
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.isCanceled() || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        ItemStack held = event.getItemStack();
        ForgingState existing = held.get(EarthCoreComponents.FORGING_STATE.get());
        if (existing == null) {
            return;
        }
        Level level = event.getLevel();
        Player player = event.getEntity();

        // Offhand Whetstone field honing when sneaking
        ItemStack offhand = player.getOffhandItem();
        if (player.isShiftKeyDown() && offhand.is(EarthForging.WHETSTONE.get())) {
            if (level instanceof ServerLevel serverLevel) {
                ForgingDisciplineMath.HoneOutcome honed = ForgingDisciplineMath.honeWithWhetstone(existing);
                if (honed.accepted()) {
                    applyForgingState(player, event.getHand(), held, honed.nextState());
                    if (!player.getAbilities().instabuild && offhand.isDamageableItem()) {
                        offhand.hurtAndBreak(1, player, EquipmentSlot.OFFHAND);
                    }
                    serverLevel.playSound(null, player.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.75F, 1.25F);
                    if (player instanceof ServerPlayer sp) {
                        sp.sendSystemMessage(Component.translatable(
                                honed.reasonKey(),
                                honed.stressRemoved(),
                                honed.nextState().edgeStrikes(),
                                honed.nextState().structuralStress()
                        ).withStyle(ChatFormatting.GREEN), true);
                    }
                } else if (player instanceof ServerPlayer sp) {
                    sp.sendSystemMessage(Component.translatable(honed.reasonKey())
                            .withStyle(ChatFormatting.YELLOW), true);
                }
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }

        // World fluid plunge quench
        if (!existing.isHotForQuench()) {
            return;
        }
        BlockHitResult hit = Item.getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        boolean isWater = level.getFluidState(pos).is(FluidTags.WATER);
        boolean isLava = level.getFluidState(pos).is(FluidTags.LAVA);
        if (!isWater && !isLava) {
            return;
        }
        if (level instanceof ServerLevel serverLevel) {
            SolutionComposition medium = isWater
                    ? EarthCoreApi.fluids().sampleWorldFluid(serverLevel, pos)
                    : null;
            performQuench(serverLevel, player, event.getHand(), held, existing, pos, medium, isLava);
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    private static void performQuench(
            ServerLevel serverLevel,
            Player player,
            InteractionHand hand,
            ItemStack held,
            ForgingState existing,
            BlockPos pos,
            SolutionComposition medium,
            boolean isLava
    ) {
        ForgingCraftEngine.QuenchOutcome outcome = EarthCoreApi.forgingCraft().quench(existing, medium, isLava);
        applyForgingState(player, hand, held, outcome.nextState());
        serverLevel.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 0.85F);
        serverLevel.sendParticles(ParticleTypes.CLOUD,
                pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D,
                16, 0.3D, 0.25D, 0.3D, 0.04D);
        if (outcome.nextState().quenchSpiritPpm() > 0) {
            serverLevel.sendParticles(ParticleTypes.ENCHANT,
                    pos.getX() + 0.5D, pos.getY() + 1.15D, pos.getZ() + 0.5D,
                    18, 0.35D, 0.3D, 0.35D, 0.08D);
        }
        if (player instanceof ServerPlayer sp) {
            Component mediumName = Component.translatable("msg.earth_core.forge.medium." + outcome.mediumId());
            if (outcome.nextState().quenchSpiritPpm() > 0) {
                sp.sendSystemMessage(Component.translatable(
                        "msg.earth_core.forge.quenched_spirit",
                        mediumName,
                        String.format("%.1f%%", outcome.nextState().quenchSpiritPpm() / 10_000.0D),
                        outcome.nextState().structuralStress()
                ).withStyle(ChatFormatting.AQUA), true);
            } else {
                sp.sendSystemMessage(Component.translatable(
                        "msg.earth_core.forge.quenched",
                        mediumName,
                        outcome.nextState().structuralStress()
                ).withStyle(ChatFormatting.YELLOW), true);
            }
        }
    }

    private static boolean hasHammerAvailable(Player player) {
        if (player.getOffhandItem().is(EarthForging.FORGING_HAMMER.get())) {
            return true;
        }
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getItem(i).is(EarthForging.FORGING_HAMMER.get())) {
                return true;
            }
        }
        return false;
    }

    private static void damageHammerIfPresent(Player player) {
        if (player.getAbilities().instabuild) {
            return;
        }
        ItemStack offhand = player.getOffhandItem();
        if (offhand.is(EarthForging.FORGING_HAMMER.get()) && offhand.isDamageableItem()) {
            offhand.hurtAndBreak(1, player, EquipmentSlot.OFFHAND);
            return;
        }
        for (int i = 0; i < 9; i++) {
            ItemStack slot = player.getInventory().getItem(i);
            if (slot.is(EarthForging.FORGING_HAMMER.get()) && slot.isDamageableItem()) {
                slot.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
                return;
            }
        }
    }

    private static void applyForgingState(Player player, InteractionHand hand, ItemStack held, ForgingState next) {
        if (held.getCount() <= 1) {
            held.set(EarthCoreComponents.FORGING_STATE.get(), next);
            return;
        }
        ItemStack single = held.copyWithCount(1);
        single.set(EarthCoreComponents.FORGING_STATE.get(), next);
        held.shrink(1);
        if (!player.getInventory().add(single)) {
            player.drop(single, false);
        }
    }

    private static boolean isForgeableBlank(ItemStack stack) {
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return EarthCoreApi.itemSubstances().find(id.toString())
                .map(ItemSubstanceRegistry.ItemSubstanceProfile::forgeableBlank)
                .orElse(false);
    }

    private static ForgingState initialStateFor(ItemStack stack) {
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return ForgingState.ofAlloy(EarthCoreApi.itemSubstances().defaultPermilleFor(id.toString()));
    }

    private static Optional<ItemSubstanceRegistry.ItemSubstanceProfile> lookupAdditive(ItemStack offhand) {
        if (offhand.isEmpty()) return Optional.empty();
        Identifier id = BuiltInRegistries.ITEM.getKey(offhand.getItem());
        return EarthCoreApi.itemSubstances().find(id.toString())
                .filter(ItemSubstanceRegistry.ItemSubstanceProfile::forgeAlloyAdditive);
    }

    private static StrikeZone pickStrikeZone(Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) {
            return StrikeZone.EDGE;
        }
        if (player.isSprinting()) {
            return StrikeZone.TIP;
        }
        double localY = hit.getLocation().y - Math.floor(hit.getLocation().y);
        if (localY > 0.88D && player.getXRot() > 45.0F) {
            return StrikeZone.TIP;
        }
        return StrikeZone.SPINE;
    }

    private static boolean isAnvilBlock(BlockState state) {
        return state.is(Blocks.ANVIL) || state.is(Blocks.CHIPPED_ANVIL) || state.is(Blocks.DAMAGED_ANVIL);
    }

    private static int resolveVanillaHeatSourceTempK(BlockState state) {
        if (state.is(Blocks.LAVA) || state.is(Blocks.LAVA_CAULDRON)) return 1750;
        if (state.is(Blocks.MAGMA_BLOCK)) return 1450;
        if (state.is(Blocks.SOUL_CAMPFIRE) && state.getOptionalValue(BlockStateProperties.LIT).orElse(true)) return 1400;
        if (state.is(Blocks.CAMPFIRE) && state.getOptionalValue(BlockStateProperties.LIT).orElse(true)) return 1150;
        if (state.is(Blocks.BLAST_FURNACE) && state.getOptionalValue(BlockStateProperties.LIT).orElse(false)) return 1500;
        if (state.is(Blocks.FURNACE) && state.getOptionalValue(BlockStateProperties.LIT).orElse(false)) return 1250;
        if (state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)) return 1300;
        return 0;
    }

    private static String formatTopAlloy(ForgingState state) {
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (var e : state.alloyPermille().entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue())).toList()) {
            if (shown >= 3) break;
            if (shown > 0) sb.append(" · ");
            String shortName = e.getKey().contains(":") ? e.getKey().substring(e.getKey().indexOf(':') + 1) : e.getKey();
            sb.append(shortName).append(' ').append(String.format("%.1f%%", e.getValue() / 10.0D));
            shown++;
        }
        return sb.toString();
    }
}
