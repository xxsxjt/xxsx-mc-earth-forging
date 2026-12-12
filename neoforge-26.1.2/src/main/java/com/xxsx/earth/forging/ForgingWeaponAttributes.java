package com.xxsx.earth.forging;

import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.forging.ForgingState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * Syncs live metallurgical combat properties (damage, attack speed, polearm reach)
 * onto real Vanilla {@link DataComponents#ATTRIBUTE_MODIFIERS} so forged weapons show
 * accurate green Vanilla stats and apply real attribute scaling without double-dipping.
 */
public final class ForgingWeaponAttributes {
    public static final Identifier SPEAR_REACH_MODIFIER_ID = Identifier.fromNamespaceAndPath("earth_forging", "forged_spear_reach");

    public enum WeaponArchetype {
        LONGSWORD(6.5D, -2.2D, 0.0D),
        WAR_PICK(5.5D, -2.6D, 0.0D),
        BATTLEAXE(8.5D, -3.0D, 0.0D),
        DAGGER(4.5D, -1.4D, 0.0D),
        SPEAR(6.0D, -2.4D, 1.25D);

        private final double baseDamageModifier;
        private final double baseSpeedOffset;
        private final double bonusReach;

        WeaponArchetype(double baseDamageModifier, double baseSpeedOffset, double bonusReach) {
            this.baseDamageModifier = baseDamageModifier;
            this.baseSpeedOffset = baseSpeedOffset;
            this.bonusReach = bonusReach;
        }

        public double baseDamageModifier() { return baseDamageModifier; }
        public double baseSpeedOffset() { return baseSpeedOffset; }
        public double bonusReach() { return bonusReach; }
    }

    private ForgingWeaponAttributes() {}

    public static boolean isForgedWeapon(ItemStack stack) {
        return archetypeOf(stack) != null;
    }

    public static WeaponArchetype archetypeOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.is(EarthForging.DAMASCUS_LONGSWORD.get())) return WeaponArchetype.LONGSWORD;
        if (stack.is(EarthForging.DAMASCUS_WAR_PICK.get())) return WeaponArchetype.WAR_PICK;
        if (stack.is(EarthForging.FORGED_BATTLEAXE.get())) return WeaponArchetype.BATTLEAXE;
        if (stack.is(EarthForging.FORGED_DAGGER.get())) return WeaponArchetype.DAGGER;
        if (stack.is(EarthForging.FORGED_SPEAR.get())) return WeaponArchetype.SPEAR;
        return null;
    }

    public static double computeScaledDamage(WeaponArchetype archetype, ForgingState state) {
        ForgingMetallurgy.CombatProfile profile = ForgingMetallurgy.evaluateCombatProfile(state);
        double totalDamage = (archetype.baseDamageModifier() + 1.0D) * profile.damageMultiplier();
        double modifier = Math.max(1.0D, totalDamage - 1.0D);
        return Math.round(modifier * 10.0D) / 10.0D;
    }

    public static double computeScaledSpeed(WeaponArchetype archetype, ForgingState state) {
        ForgingMetallurgy.CombatProfile profile = ForgingMetallurgy.evaluateCombatProfile(state);
        double bonus = 0.0D;
        if (state != null) {
            if (state.quenched() && state.tempered() && state.structuralStress() <= 25) {
                bonus += 0.15D;
            }
            if (state.spineStrikes() >= 3 && state.edgeStrikes() >= 4) {
                bonus += 0.10D;
            }
            if (profile.alloyClass() == ForgingMetallurgy.AlloyClass.GILDED_ALLOY
                    || profile.alloyClass() == ForgingMetallurgy.AlloyClass.SPIRIT_ALLOY) {
                bonus += 0.10D;
            }
            if (state.structuralStress() >= 80) {
                bonus -= 0.10D;
            }
        }
        double raw = archetype.baseSpeedOffset() + bonus;
        double clamped = Math.max(-3.35D, Math.min(-0.60D, raw));
        return Math.round(clamped * 100.0D) / 100.0D;
    }

    public static void applyWeaponAttributes(ItemStack stack) {
        WeaponArchetype archetype = archetypeOf(stack);
        if (archetype == null) return;
        ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
        double dmgMod = computeScaledDamage(archetype, fs);
        double spdMod = computeScaledSpeed(archetype, fs);

        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder()
                .add(
                        Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, dmgMod, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND
                )
                .add(
                        Attributes.ATTACK_SPEED,
                        new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, spdMod, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND
                );
        if (archetype.bonusReach() > 0.0D) {
            builder.add(
                    Attributes.ENTITY_INTERACTION_RANGE,
                    new AttributeModifier(SPEAR_REACH_MODIFIER_ID, archetype.bonusReach(), AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND
            );
        }
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, builder.build());
    }

    public static boolean hasSyncedForgedAttributes(ItemStack stack) {
        if (!isForgedWeapon(stack)) return false;
        for (var entry : stack.getComponentsPatch().entrySet()) {
            if (entry.getKey().equals(DataComponents.ATTRIBUTE_MODIFIERS) && entry.getValue().isPresent()) {
                return true;
            }
        }
        return false;
    }
}
