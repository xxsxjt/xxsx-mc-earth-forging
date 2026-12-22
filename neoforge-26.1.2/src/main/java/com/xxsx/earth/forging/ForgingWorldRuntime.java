package com.xxsx.earth.forging;

import com.xxsx.earth.core.api.v1.EarthCoreApi;
import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.component.SolutionComposition;
import com.xxsx.earth.core.forging.ForgingCraftEngine;
import com.xxsx.earth.core.forging.StrikeZone;
import com.xxsx.earth.core.forging.ForgingState;
import com.xxsx.earth.core.matter.ItemSubstanceRegistry;
import java.util.Locale;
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
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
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
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * In-world forging runtime & combat scaling owned by {@code earth_forging}:
 * - Dedicated workshop blocks (Forge Hearth, Smithing Anvil Station, Quench Trough, Grindstone Wheel)
 *   run physical BlockEntity state machines directly on their Block classes.
 * - This runtime handles fallback vanilla heat/anvil/world-fluid quenching, portable Whetstone honing,
 *   and real {@link ForgingState} combat damage scaling on forged Damascus weapons.
 */
public final class ForgingWorldRuntime {
    public static final ThreadLocal<Boolean> IN_WEAPON_SKILL = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private ForgingWorldRuntime() {}

    public static boolean isHeatableItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        boolean hasState = stack.get(EarthCoreComponents.FORGING_STATE.get()) != null;
        return ForgingDisciplineMath.isHearthHeatable(
                id.toString(),
                hasState,
                isForgeableBlank(stack),
                stack.isDamageableItem()
        );
    }

    /**
     * Gentle passive air cooling for hot forged items stored in the player's inventory slots
     * (skips mainhand & offhand because EarthCore's WorldForgingHooks already cools held hands).
     */
    public static void onPlayerTickInventoryCooling(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || player.tickCount % 60 != 0) {
            return;
        }
        int selectedSlot = player.getInventory().getSelectedSlot();
        int size = player.getInventory().getContainerSize();
        for (int i = 0; i < size; i++) {
            if (i == selectedSlot) {
                continue;
            }
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.isEmpty() || stack == player.getOffhandItem()) {
                continue;
            }
            ForgingState st = stack.get(EarthCoreComponents.FORGING_STATE.get());
            if (st != null && st.temperatureK() > ForgingState.AMBIENT_TEMP_K) {
                stack.set(EarthCoreComponents.FORGING_STATE.get(),
                        EarthCoreApi.forgingCraft().cool(st, ForgingState.AMBIENT_TEMP_K, 0.05D));
            }
        }
    }

    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (Boolean.TRUE.equals(IN_WEAPON_SKILL.get())) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker)) {
            return;
        }
        if (event.getSource().getDirectEntity() != attacker) {
            return;
        }
        ItemStack weapon = attacker.getMainHandItem();
        if (weapon.isEmpty()) {
            return;
        }
        boolean isDamascusSword = weapon.is(EarthForging.DAMASCUS_LONGSWORD.get());
        boolean isDamascusPick = weapon.is(EarthForging.DAMASCUS_WAR_PICK.get());
        boolean isBattleaxe = weapon.is(EarthForging.FORGED_BATTLEAXE.get());
        boolean isDagger = weapon.is(EarthForging.FORGED_DAGGER.get());
        boolean isForgedWeapon = ForgingWeaponAttributes.isForgedWeapon(weapon);
        ForgingState fs = weapon.get(EarthCoreComponents.FORGING_STATE.get());
        if (!isForgedWeapon && (fs == null || !fs.quenched())) {
            return;
        }
        ForgingMetallurgy.CombatProfile profile = ForgingMetallurgy.evaluateCombatProfile(fs);
        // Synced forged weapons already bake profile.damageMultiplier() into ATTACK_DAMAGE attributes!
        float mult = isForgedWeapon
                ? (ForgingWeaponAttributes.hasSyncedForgedAttributes(weapon) ? 1.0F : profile.damageMultiplier())
                : Math.max(1.0F, Math.min(1.28F, profile.damageMultiplier()));
        LivingEntity victim = event.getEntity();
        // Forged Battleaxe shatters blocking player shields on melee hit
        if (isBattleaxe && victim instanceof Player blockingVictim && blockingVictim.isBlocking()) {
            ItemStack shield = blockingVictim.getUseItem();
            if (!shield.isEmpty()) {
                blockingVictim.getCooldowns().addCooldown(shield, 100);
            }
            blockingVictim.stopUsingItem();
            if (attacker instanceof ServerPlayer sp) {
                sp.sendOverlayMessage(Component.translatable("message.earth_forging.shield_shattered"));
            }
        }
        // Forged Dagger +35% backstab or falling air-crit bonus
        if (isDagger) {
            boolean airCrit = attacker.fallDistance > 0.0F && !attacker.onGround();
            var atkLook = attacker.getLookAngle();
            var vicLook = victim.getLookAngle();
            double horizDot = atkLook.x * vicLook.x + atkLook.z * vicLook.z;
            boolean backstab = horizDot > 0.45D;
            if (airCrit || backstab) {
                mult += 0.35F;
                if (victim.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + 1.1, victim.getZ(), 10, 0.25, 0.3, 0.25, 0.12);
                }
            }
        }
        // Tip strikes + War Pick geometry deliver real armor piercing against armored enemies
        int armor = victim.getArmorValue();
        if (armor > 0 && fs != null && fs.quenched()) {
            float pierceScale = Math.min(1.0F, armor / 16.0F);
            mult += profile.armorPierceBonus() * pierceScale;
            if (isDamascusPick) {
                mult += Math.min(0.18F, armor * 0.01F);
            }
        }
        if (fs != null && fs.quenched()) {
            String medium = fs.quenchMedium();
            if ("lava".equals(medium)) {
                victim.igniteForSeconds("infernal_resonance".equals(profile.resonanceKey()) ? 5.0F : 3.0F);
                if (victim.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.FLAME, victim.getX(), victim.getY() + 1.0, victim.getZ(), 8, 0.25, 0.35, 0.25, 0.04);
                }
            } else if ("holy_water".equals(medium) && victim.is(EntityTypeTags.UNDEAD)) {
                mult += "holy_resonance".equals(profile.resonanceKey()) ? 0.34F : 0.22F;
                if (victim.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.ENCHANT, victim.getX(), victim.getY() + 1.0, victim.getZ(), 12, 0.3, 0.4, 0.3, 0.06);
                }
            } else if ("spirit_spring".equals(medium) || "liquid_aether".equals(medium) || "resonant_flux".equals(medium)) {
                victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 55, 0));
                if (victim.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.END_ROD, victim.getX(), victim.getY() + 1.0, victim.getZ(), 8, 0.25, 0.35, 0.25, 0.03);
                }
            }
            if (fs.structuralStress() <= 35 && fs.foldingCount() >= 4 && victim.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + 1.0, victim.getZ(), 6, 0.2, 0.25, 0.2, 0.06);
                sl.playSound(null, victim.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.22F, 1.85F);
                if (isDamascusSword) {
                    victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0));
                }
            }
        }
        float nextAmount = event.getAmount() * mult + (fs != null && fs.quenched() ? profile.arcanePulseDamage() : 0.0F);
        if (Math.abs(nextAmount - event.getAmount()) > 0.001F) {
            event.setAmount(nextAmount);
        }
        // Spine toughness durability save vs. Cast-Iron / untempered brittleness chip!
        if (attacker instanceof ServerPlayer sp && !sp.getAbilities().instabuild && weapon.isDamageableItem()) {
            float roll = sp.getRandom().nextFloat();
            if (profile.brittleChipChance() > 0.02F && roll < profile.brittleChipChance()) {
                weapon.hurtAndBreak(2, sp, EquipmentSlot.MAINHAND);
                sp.level().playSound(null, sp.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.35F, 1.7F);
                sp.sendSystemMessage(Component.translatable("message.earth_forging.blade_brittle_chip").withStyle(ChatFormatting.RED), true);
            } else if (profile.durabilitySaveChance() > 0.05F && weapon.getDamageValue() > 0 && roll > (1.0F - profile.durabilitySaveChance())) {
                weapon.setDamageValue(Math.max(0, weapon.getDamageValue() - 1));
            }
        }
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);

        // Dedicated physical workshop stations own their own BlockEntity interactions
        if (state.is(EarthForging.FORGE_HEARTH.get())
                || state.is(EarthForging.SMITHING_ANVIL_STATION.get())
                || state.is(EarthForging.QUENCH_TROUGH.get())
                || state.is(EarthForging.GRINDSTONE_WHEEL.get())) {
            return;
        }

        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        if (held.isEmpty() || !isHeatableItem(held)) {
            return;
        }
        ForgingState existing = held.get(EarthCoreComponents.FORGING_STATE.get());
        boolean holdingTongs = player.getOffhandItem().is(EarthForging.SMITHING_TONGS.get());

        // 1. Heat / temper on vanilla heat sources (campfire, furnace, blast furnace, lava)
        int heatTemp = resolveVanillaHeatSourceTempK(state);
        if (heatTemp > 0) {
            double heatRate = holdingTongs ? 0.42D : 0.34D;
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
                        ).withStyle(ChatFormatting.RED), true);
                    } else {
                        Component band = Component.translatable(next.isHotForForging()
                                ? "msg.earth_core.forge.temp_forge_ready"
                                : "msg.earth_core.forge.temp_warming");
                        sp.sendSystemMessage(Component.translatable(
                                "msg.earth_core.forge.heated",
                                next.temperatureK(), band
                        ).withStyle(next.isHotForForging() ? ChatFormatting.RED : ChatFormatting.GOLD), true);
                    }
                }
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }

        // 2. Vanilla Anvil fallback: Whetstone honing, alloy folding, or zone hammering
        if (isAnvilBlock(state) && existing != null) {
            ItemStack offhand = player.getOffhandItem();
            if (offhand.is(EarthForging.WHETSTONE.get())) {
                if (level instanceof ServerLevel serverLevel) {
                    ForgingDisciplineMath.HoneOutcome honed = ForgingDisciplineMath.honeWithWhetstone(existing);
                    if (honed.accepted()) {
                        applyForgingState(player, event.getHand(), held, honed.nextState());
                        if (!player.getAbilities().instabuild && offhand.isDamageableItem()) {
                            offhand.hurtAndBreak(1, player, EquipmentSlot.OFFHAND);
                        }
                        serverLevel.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.85F, 1.15F);
                        serverLevel.sendParticles(ParticleTypes.CRIT,
                                pos.getX() + 0.5D, pos.getY() + 1.02D, pos.getZ() + 0.5D,
                                8, 0.2D, 0.12D, 0.2D, 0.04D);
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

            if (level instanceof ServerLevel serverLevel) {
                ForgingState cur = existing;
                boolean hasHammer = hasHammerAvailable(player);
                Optional<ItemSubstanceRegistry.ItemSubstanceProfile> additive = lookupAdditive(offhand);
                if (additive.isPresent()) {
                    ItemSubstanceRegistry.ItemSubstanceProfile addProfile = additive.get();
                    ForgingCraftEngine.FoldOutcome outcome = EarthCoreApi.forgingCraft().foldAdditive(cur, addProfile.composition(), addProfile.forgeFoldPermille());
                    if (outcome.accepted()) {
                        applyForgingState(player, event.getHand(), held, outcome.nextState());
                        if (!player.getAbilities().instabuild) {
                            offhand.shrink(1);
                        }
                        damageHammerIfPresent(player);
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
                    if (strike.crackedUntempered()) {
                        serverLevel.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.65F, 1.35F);
                        serverLevel.sendParticles(ParticleTypes.CRIT,
                                pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D,
                                10, 0.2D, 0.15D, 0.2D, 0.06D);
                    } else {
                        serverLevel.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS,
                                0.85F, strike.coldWorked() ? 1.45F : 1.0F);
                        serverLevel.sendParticles(strike.coldWorked() ? ParticleTypes.SMOKE : ParticleTypes.LAVA,
                                pos.getX() + 0.5D, pos.getY() + 1.02D, pos.getZ() + 0.5D,
                                strike.coldWorked() ? 4 : 9, 0.18D, 0.1D, 0.18D, 0.04D);
                    }
                    if (player instanceof ServerPlayer sp) {
                        String key = strike.crackedUntempered()
                                ? "msg.earth_core.forge.struck_cracked"
                                : (strike.coldWorked() ? "msg.earth_core.forge.struck_cold" : "msg.earth_core.forge.struck_hot");
                        sp.sendSystemMessage(Component.translatable(
                                key,
                                Component.translatable("msg.earth_core.forge.zone." + zone.name().toLowerCase()),
                                refined.spineStrikes(), refined.edgeStrikes(), refined.tipStrikes(),
                                refined.structuralStress()
                        ).withStyle(strike.crackedUntempered() ? ChatFormatting.RED
                                : (strike.coldWorked() ? ChatFormatting.YELLOW : ChatFormatting.GOLD)), true);
                    }
                }
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.isCanceled() || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        ForgingState existing = held.get(EarthCoreComponents.FORGING_STATE.get());
        if (existing == null) {
            return;
        }
        Level level = event.getLevel();

        // Portable Whetstone honing when sneaking with Whetstone in offhand
        ItemStack offhand = player.getOffhandItem();
        if (player.isShiftKeyDown() && offhand.is(EarthForging.WHETSTONE.get())) {
            if (level instanceof ServerLevel serverLevel) {
                ForgingDisciplineMath.HoneOutcome honed = ForgingDisciplineMath.honeWithWhetstone(existing);
                if (honed.accepted()) {
                    applyForgingState(player, event.getHand(), held, honed.nextState());
                    if (!player.getAbilities().instabuild && offhand.isDamageableItem()) {
                        offhand.hurtAndBreak(1, player, EquipmentSlot.OFFHAND);
                    }
                    serverLevel.playSound(null, player.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.8F, 1.2F);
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

        // World fluid plunge quench (rivers, lakes, lava pools)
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
                        String.format(Locale.ROOT, "%.1f", outcome.nextState().quenchSpiritPpm() / 10_000.0D),
                        outcome.nextState().structuralStress()
                ).withStyle(ChatFormatting.AQUA), true);
            } else {
                sp.sendSystemMessage(Component.translatable(
                        "msg.earth_core.forge.quenched_medium",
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
            ForgingWeaponAttributes.applyWeaponAttributes(held);
            return;
        }
        ItemStack single = held.copyWithCount(1);
        single.set(EarthCoreComponents.FORGING_STATE.get(), next);
        ForgingWeaponAttributes.applyWeaponAttributes(single);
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
        return ForgingBlockEntities.ForgeHearthBlockEntity.initialStateFor(stack);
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
            sb.append(shortName).append(' ' ).append(String.format("%.1f%%", e.getValue() / 10.0D));
            shown++;
        }
        return sb.toString();
    }
}
