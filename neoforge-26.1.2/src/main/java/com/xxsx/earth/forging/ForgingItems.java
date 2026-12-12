package com.xxsx.earth.forging;

import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.forging.ForgingState;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Custom forging tools, refractory consumables, billets, and forged Damascus weapons.
 * Active weapon skills require Sneak+Right-Click (preventing accidental misfires), only strike hostiles/attackers
 * (never friendly villagers or tamed pets), use physical playerAttack damage, and scale with ForgingState quality.
 */
public final class ForgingItems {
    private ForgingItems() {}

    private static boolean isHostileTarget(LivingEntity entity, Player player) {
        if (entity == player || !entity.isAlive()) return false;
        if (entity instanceof Enemy) return true;
        return entity instanceof Mob mob && mob.getTarget() == player;
    }

    public static final class ForgingHammerItem extends Item {
        public ForgingHammerItem(Properties properties) { super(properties); }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (!player.isShiftKeyDown()) return InteractionResult.PASS;
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide() && level instanceof ServerLevel sl) {
                AABB area = player.getBoundingBox().inflate(4.5D, 2.5D, 4.5D);
                int repaired = 0;
                for (IronGolem golem : sl.getEntitiesOfClass(IronGolem.class, area)) {
                    if (golem.getHealth() < golem.getMaxHealth()) {
                        golem.heal(16.0F);
                        sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, golem.getX(), golem.getY() + 1.5D, golem.getZ(), 10, 0.4D, 0.5D, 0.4D, 0.05D);
                        repaired++;
                    }
                }
                int stunned = 0;
                for (LivingEntity hostile : sl.getEntitiesOfClass(LivingEntity.class, area, e -> isHostileTarget(e, player))) {
                    Vec3 push = hostile.position().subtract(player.position()).normalize();
                    hostile.push(push.x * 0.95D, 0.35D, push.z * 0.95D);
                    hostile.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1));
                    stunned++;
                }
                if (repaired > 0 || stunned > 0) {
                    sl.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.75F, 1.35F);
                    sl.sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 0.8D, player.getZ(), 18, 1.4D, 0.3D, 1.4D, 0.1D);
                    if (stack.isDamageableItem() && !player.getAbilities().instabuild) {
                        stack.hurtAndBreak(2, player, hand);
                    }
                    player.getCooldowns().addCooldown(stack, 80);
                    player.sendOverlayMessage(Component.translatable("message.earth_forging.hammer_resonance", repaired, stunned));
                    return InteractionResult.SUCCESS;
                }
            }
            return InteractionResult.PASS;
        }
    }

    public static final class SmithingTongsItem extends Item {
        public SmithingTongsItem(Properties properties) { super(properties); }
    }

    public static final class WhetstoneItem extends Item {
        public WhetstoneItem(Properties properties) { super(properties); }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            ItemStack whet = player.getItemInHand(hand);
            InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            ItemStack target = player.getItemInHand(otherHand);
            if (target.isEmpty() || !target.isDamageableItem()) return InteractionResult.PASS;
            if (!level.isClientSide() && level instanceof ServerLevel sl) {
                ForgingState fs = target.get(EarthCoreComponents.FORGING_STATE.get());
                if (fs != null) {
                    if (fs.temperatureK() > 420) {
                        player.sendOverlayMessage(Component.translatable("msg.earth_forging.whetstone.too_hot"));
                        return InteractionResult.CONSUME;
                    }
                    if (!fs.quenched()) {
                        player.sendOverlayMessage(Component.translatable("msg.earth_forging.whetstone.needs_quench"));
                        return InteractionResult.CONSUME;
                    }
                }
                boolean repaired = target.getDamageValue() > 0;
                if (repaired) {
                    target.setDamageValue(Math.max(0, target.getDamageValue() - 25));
                }
                boolean honed = false;
                if (fs != null && fs.structuralStress() > 0) {
                    target.set(EarthCoreComponents.FORGING_STATE.get(), new ForgingState(
                            fs.alloyPermille(), fs.temperatureK(), fs.spineStrikes(), Math.min(8, fs.edgeStrikes() + 1), fs.tipStrikes(),
                            fs.quenched(), fs.quenchMedium(), fs.quenchSpiritPpm(), fs.tempered(), fs.temperCycles(),
                            Math.max(0, fs.structuralStress() - 25), fs.foldingCount()));
                    ForgingWeaponAttributes.applyWeaponAttributes(target);
                    honed = true;
                }
                if (repaired || honed) {
                    sl.playSound(null, player.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.8F, 1.2F);
                    sl.sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 1.0D, player.getZ(), 10, 0.35D, 0.25D, 0.35D, 0.08D);
                    if (whet.isDamageableItem() && !player.getAbilities().instabuild) {
                        whet.hurtAndBreak(1, player, hand);
                    }
                    player.getCooldowns().addCooldown(whet, 40);
                    player.sendOverlayMessage(Component.translatable("message.earth_forging.whetstone_field_hone"));
                    return InteractionResult.SUCCESS;
                }
            }
            return InteractionResult.PASS;
        }
    }

    public static final class DamascusLongswordItem extends Item {
        public DamascusLongswordItem(Properties properties) { super(properties); }
        @Override
        public Component getName(ItemStack stack) {
            ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs == null) return super.getName(stack);
            ForgingMetallurgy.AlloyClass cls = ForgingMetallurgy.classify(fs);
            return Component.translatable("item.earth_forging.dynamic_longsword", Component.translatable(cls.translationKey()));
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (!player.isShiftKeyDown()) return InteractionResult.PASS;
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide() && level instanceof ServerLevel sl) {
                ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
                ForgingMetallurgy.CombatProfile profile = ForgingMetallurgy.evaluateCombatProfile(fs);
                float baseDmg = 6.5F * profile.damageMultiplier() + profile.arcanePulseDamage();
                String medium = fs != null && fs.quenched() ? fs.quenchMedium() : "none";
                AABB sweepBox = player.getBoundingBox().inflate(3.8D, 1.5D, 3.8D);
                List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, sweepBox, e -> isHostileTarget(e, player));
                for (LivingEntity e : targets) {
                    float dmg = ("holy_water".equals(medium) && e.is(EntityTypeTags.UNDEAD)) ? baseDmg * 1.25F : baseDmg;
                    ForgingWorldRuntime.IN_WEAPON_SKILL.set(Boolean.TRUE);
                    try {
                        e.hurtServer(sl, level.damageSources().playerAttack(player), dmg);
                    } finally {
                        ForgingWorldRuntime.IN_WEAPON_SKILL.set(Boolean.FALSE);
                    }
                    Vec3 kb = e.position().subtract(player.position()).normalize();
                    e.push(kb.x * 0.7D, 0.25D, kb.z * 0.7D);
                    if ("lava".equals(medium)) e.igniteForSeconds(3.0F);
                    else if ("spirit_spring".equals(medium) || "liquid_aether".equals(medium) || "resonant_flux".equals(medium)) {
                        e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 1));
                    }
                }
                player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 35, 0));
                for (int i = 0; i < 16; i++) {
                    double ang = (Math.PI * 2.0 * i) / 16.0;
                    double px = player.getX() + Math.cos(ang) * 2.4D;
                    double pz = player.getZ() + Math.sin(ang) * 2.4D;
                    sl.sendParticles(
                            "lava".equals(medium) ? ParticleTypes.FLAME : ParticleTypes.SWEEP_ATTACK,
                            px, player.getY() + 1.0D, pz, 1, 0.0D, 0.0D, 0.0D, 0.0D);
                }
                sl.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0F, 1.15F);
                sl.playSound(null, player.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.35F, 1.85F);
                if (!player.getAbilities().instabuild) stack.hurtAndBreak(3, player, hand);
                player.getCooldowns().addCooldown(stack, 100);
                player.sendOverlayMessage(Component.translatable("message.earth_forging.sword_whirlwind", targets.size()));
            }
            return InteractionResult.SUCCESS;
        }
    }

    public static final class DamascusWarPickItem extends Item {
        public DamascusWarPickItem(Properties properties) { super(properties); }
        @Override
        public Component getName(ItemStack stack) {
            ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs == null) return super.getName(stack);
            ForgingMetallurgy.AlloyClass cls = ForgingMetallurgy.classify(fs);
            return Component.translatable("item.earth_forging.dynamic_war_pick", Component.translatable(cls.translationKey()));
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (!player.isShiftKeyDown()) return InteractionResult.PASS;
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide() && level instanceof ServerLevel sl) {
                ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
                ForgingMetallurgy.CombatProfile profile = ForgingMetallurgy.evaluateCombatProfile(fs);
                float mult = profile.damageMultiplier();
                String medium = fs != null && fs.quenched() ? fs.quenchMedium() : "none";
                Vec3 look = player.getLookAngle().normalize();
                Vec3 center = player.position().add(look.scale(2.8D));
                AABB box = new AABB(center.x - 2.6, center.y - 1.2, center.z - 2.6, center.x + 2.6, center.y + 2.2, center.z + 2.6);
                List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, box, e -> isHostileTarget(e, player));
                for (LivingEntity e : targets) {
                    float armorBonus = 1.0F + Math.min(0.25F, e.getArmorValue() * 0.015F);
                    float undeadBonus = ("holy_water".equals(medium) && e.is(EntityTypeTags.UNDEAD)) ? 1.25F : 1.0F;
                    ForgingWorldRuntime.IN_WEAPON_SKILL.set(Boolean.TRUE);
                    try {
                        e.hurtServer(sl, level.damageSources().playerAttack(player), 6.0F * mult * armorBonus * undeadBonus);
                    } finally {
                        ForgingWorldRuntime.IN_WEAPON_SKILL.set(Boolean.FALSE);
                    }
                    e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 1));
                    e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 1));
                    if ("lava".equals(medium)) e.igniteForSeconds(3.0F);
                }
                sl.sendParticles(ParticleTypes.LAVA, center.x, center.y + 0.3D, center.z, 18, 1.3D, 0.25D, 1.3D, 0.08D);
                sl.sendParticles(ParticleTypes.CRIT, center.x, center.y + 0.5D, center.z, 22, 1.4D, 0.4D, 1.4D, 0.12D);
                sl.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.9F, 0.82F);
                if (!player.getAbilities().instabuild) stack.hurtAndBreak(4, player, hand);
                player.getCooldowns().addCooldown(stack, 120);
                player.sendOverlayMessage(Component.translatable("message.earth_forging.warpick_shatter", targets.size()));
            }
            return InteractionResult.SUCCESS;
        }
    }

    public static final class ForgedBattleaxeItem extends Item {
        public ForgedBattleaxeItem(Properties properties) { super(properties); }
        @Override
        public Component getName(ItemStack stack) {
            ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs == null) return super.getName(stack);
            ForgingMetallurgy.AlloyClass cls = ForgingMetallurgy.classify(fs);
            return Component.translatable("item.earth_forging.dynamic_battleaxe", Component.translatable(cls.translationKey()));
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (!player.isShiftKeyDown()) return InteractionResult.PASS;
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide() && level instanceof ServerLevel sl) {
                ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
                ForgingMetallurgy.CombatProfile profile = ForgingMetallurgy.evaluateCombatProfile(fs);
                float baseDmg = 8.5F * profile.damageMultiplier() + profile.arcanePulseDamage();
                String medium = fs != null && fs.quenched() ? fs.quenchMedium() : "none";
                Vec3 look = player.getLookAngle().normalize();
                Vec3 center = player.position().add(look.scale(2.4D));
                AABB box = new AABB(center.x - 2.4, center.y - 1.2, center.z - 2.4, center.x + 2.4, center.y + 2.2, center.z + 2.4);
                List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, box, e -> isHostileTarget(e, player));
                for (LivingEntity e : targets) {
                    if (e instanceof Player tp && tp.isBlocking()) {
                        ItemStack shield = tp.getUseItem();
                        if (!shield.isEmpty()) {
                            tp.getCooldowns().addCooldown(shield, 100);
                        }
                        tp.stopUsingItem();
                    }
                    float dmg = ("holy_water".equals(medium) && e.is(EntityTypeTags.UNDEAD)) ? baseDmg * 1.25F : baseDmg;
                    ForgingWorldRuntime.IN_WEAPON_SKILL.set(Boolean.TRUE);
                    try {
                        e.hurtServer(sl, level.damageSources().playerAttack(player), dmg);
                    } finally {
                        ForgingWorldRuntime.IN_WEAPON_SKILL.set(Boolean.FALSE);
                    }
                    Vec3 kb = e.position().subtract(player.position()).normalize();
                    e.push(kb.x * 0.9D, 0.3D, kb.z * 0.9D);
                    e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1));
                    if ("lava".equals(medium)) e.igniteForSeconds(3.5F);
                }
                sl.sendParticles(ParticleTypes.CRIT, center.x, center.y + 0.9D, center.z, 22, 1.3D, 0.4D, 1.3D, 0.14D);
                sl.sendParticles(ParticleTypes.SWEEP_ATTACK, center.x, center.y + 1.0D, center.z, 3, 0.6D, 0.2D, 0.6D, 0.0D);
                sl.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.85F, 0.72F);
                if (!player.getAbilities().instabuild) stack.hurtAndBreak(4, player, hand);
                player.getCooldowns().addCooldown(stack, 130);
                player.sendOverlayMessage(Component.translatable("message.earth_forging.battleaxe_cleave", targets.size()));
            }
            return InteractionResult.SUCCESS;
        }
    }

    public static final class ForgedDaggerItem extends Item {
        public ForgedDaggerItem(Properties properties) { super(properties); }
        @Override
        public Component getName(ItemStack stack) {
            ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs == null) return super.getName(stack);
            ForgingMetallurgy.AlloyClass cls = ForgingMetallurgy.classify(fs);
            return Component.translatable("item.earth_forging.dynamic_dagger", Component.translatable(cls.translationKey()));
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (!player.isShiftKeyDown()) return InteractionResult.PASS;
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide() && level instanceof ServerLevel sl) {
                ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
                ForgingMetallurgy.CombatProfile profile = ForgingMetallurgy.evaluateCombatProfile(fs);
                float baseDmg = 5.5F * profile.damageMultiplier() + profile.arcanePulseDamage();
                String medium = fs != null && fs.quenched() ? fs.quenchMedium() : "none";
                Vec3 look = player.getLookAngle();
                Vec3 dash = new Vec3(look.x, 0.0D, look.z).normalize();
                if (dash.lengthSqr() > 0.01D) {
                    player.push(dash.x * 0.95D, 0.22D, dash.z * 0.95D);
                    player.hurtMarked = true;
                }
                Vec3 mid = player.position().add(look.normalize().scale(2.2D));
                AABB box = new AABB(mid.x - 1.9, mid.y - 1.0, mid.z - 1.9, mid.x + 1.9, mid.y + 2.0, mid.z + 1.9);
                List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, box, e -> isHostileTarget(e, player));
                for (LivingEntity e : targets) {
                    float dmg = ("holy_water".equals(medium) && e.is(EntityTypeTags.UNDEAD)) ? baseDmg * 1.25F : baseDmg;
                    ForgingWorldRuntime.IN_WEAPON_SKILL.set(Boolean.TRUE);
                    try {
                        e.hurtServer(sl, level.damageSources().playerAttack(player), dmg);
                    } finally {
                        ForgingWorldRuntime.IN_WEAPON_SKILL.set(Boolean.FALSE);
                    }
                    if ("lava".equals(medium)) e.igniteForSeconds(2.5F);
                    else if ("spirit_spring".equals(medium) || "liquid_aether".equals(medium) || "resonant_flux".equals(medium)) {
                        e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 70, 1));
                    }
                }
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 50, 1));
                sl.sendParticles(ParticleTypes.CRIT, mid.x, mid.y + 0.9D, mid.z, 16, 0.9D, 0.35D, 0.9D, 0.12D);
                sl.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0F, 1.45F);
                if (!player.getAbilities().instabuild) stack.hurtAndBreak(2, player, hand);
                player.getCooldowns().addCooldown(stack, 70);
                player.sendOverlayMessage(Component.translatable("message.earth_forging.dagger_lunge", targets.size()));
            }
            return InteractionResult.SUCCESS;
        }
    }

    public static final class ForgedSpearItem extends Item {
        public ForgedSpearItem(Properties properties) { super(properties); }
        @Override
        public Component getName(ItemStack stack) {
            ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs == null) return super.getName(stack);
            ForgingMetallurgy.AlloyClass cls = ForgingMetallurgy.classify(fs);
            return Component.translatable("item.earth_forging.dynamic_spear", Component.translatable(cls.translationKey()));
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (!player.isShiftKeyDown()) return InteractionResult.PASS;
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide() && level instanceof ServerLevel sl) {
                ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
                ForgingMetallurgy.CombatProfile profile = ForgingMetallurgy.evaluateCombatProfile(fs);
                float baseDmg = 6.8F * profile.damageMultiplier() + profile.arcanePulseDamage();
                String medium = fs != null && fs.quenched() ? fs.quenchMedium() : "none";
                Vec3 look = player.getLookAngle().normalize();
                java.util.Set<Integer> hitIds = new java.util.HashSet<>();
                int hits = 0;
                for (double dist = 1.4D; dist <= 5.2D; dist += 1.25D) {
                    Vec3 p = player.getEyePosition().add(look.scale(dist));
                    sl.sendParticles(ParticleTypes.CRIT, p.x, p.y - 0.15D, p.z, 3, 0.15D, 0.15D, 0.15D, 0.04D);
                    AABB box = new AABB(p.x - 1.0, p.y - 1.1, p.z - 1.0, p.x + 1.0, p.y + 1.1, p.z + 1.0);
                    for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, en -> isHostileTarget(en, player))) {
                        if (!hitIds.add(e.getId())) continue;
                        hits++;
                        float dmg = ("holy_water".equals(medium) && e.is(EntityTypeTags.UNDEAD)) ? baseDmg * 1.25F : baseDmg;
                        ForgingWorldRuntime.IN_WEAPON_SKILL.set(Boolean.TRUE);
                        try {
                            e.hurtServer(sl, level.damageSources().playerAttack(player), dmg);
                        } finally {
                            ForgingWorldRuntime.IN_WEAPON_SKILL.set(Boolean.FALSE);
                        }
                        e.push(look.x * 0.55D, 0.18D, look.z * 0.55D);
                        if ("lava".equals(medium)) e.igniteForSeconds(3.0F);
                        else if ("spirit_spring".equals(medium) || "liquid_aether".equals(medium) || "resonant_flux".equals(medium)) {
                            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 0));
                        }
                    }
                }
                sl.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0F, 1.25F);
                if (!player.getAbilities().instabuild) stack.hurtAndBreak(3, player, hand);
                player.getCooldowns().addCooldown(stack, 95);
                player.sendOverlayMessage(Component.translatable("message.earth_forging.spear_thrust", hits));
            }
            return InteractionResult.SUCCESS;
        }
    }

    public static final class AlloyBilletItem extends Item {
        public AlloyBilletItem(Properties properties) { super(properties); }
        @Override
        public Component getName(ItemStack stack) {
            ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs == null) return super.getName(stack);
            ForgingMetallurgy.AlloyClass cls = ForgingMetallurgy.classify(fs);
            return Component.translatable("item.earth_forging.dynamic_billet", Component.translatable(cls.translationKey()));
        }
    }
    public static final class CruciblePotItem extends Item {
        public CruciblePotItem(Properties properties) { super(properties); }
    }
    public static final class DamascusBilletItem extends Item {
        public DamascusBilletItem(Properties properties) { super(properties); }
        @Override
        public Component getName(ItemStack stack) {
            ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs == null) return super.getName(stack);
            ForgingMetallurgy.AlloyClass cls = ForgingMetallurgy.classify(fs);
            return Component.translatable("item.earth_forging.dynamic_folded_billet", Component.translatable(cls.translationKey()));
        }
    }
    public static final class FluxPowderItem extends Item {
        public FluxPowderItem(Properties properties) { super(properties); }
    }
    public static final class MasterworkPommelItem extends Item {
        public MasterworkPommelItem(Properties properties) { super(properties); }
    }
}
