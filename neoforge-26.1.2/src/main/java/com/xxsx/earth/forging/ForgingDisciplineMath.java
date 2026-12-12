package com.xxsx.earth.forging;

import com.xxsx.earth.core.component.SolutionComposition;
import com.xxsx.earth.core.forging.ForgingCraftEngine;
import com.xxsx.earth.core.forging.ForgingState;
import com.xxsx.earth.core.matter.SubstanceRegistry;
import java.util.Locale;

/**
 * Pure, deterministic metallurgy and workshop math for Earth: Forging.
 * Decoupled from Minecraft runtime classes so all formulas are directly unit-tested.
 */
public final class ForgingDisciplineMath {
    public static final int HEARTH_TEMP_UNLIT_K = ForgingState.AMBIENT_TEMP_K;
    public static final int HEARTH_TEMP_COAL_K = 1260;
    public static final int HEARTH_TEMP_BELLOWS_K = 1480;
    public static final int HEARTH_TEMP_BLAZE_K = 1720;

    public static final int BARE_HAND_BURN_TEMP_K = 700;
    public static final int CRUCIBLE_SMELT_TICKS = 80;
    public static final int QUENCH_IMMERSION_TICKS = 20;
    public static final int GRINDSTONE_PASSES_REQUIRED = 3;
    public static final int ANVIL_FOLD_HITS_REQUIRED = 4;
    public static final int ANVIL_BLADE_HITS_REQUIRED = 6;
    public static final int ANVIL_POMMEL_HITS_REQUIRED = 2;
    public static final int ANVIL_TEMP_LOSS_PER_HIT_K = 25;

    private ForgingDisciplineMath() {}

    public static int hearthTemperatureK(int heatLevel) {
        return switch (Math.max(0, Math.min(3, heatLevel))) {
            case 1 -> HEARTH_TEMP_COAL_K;
            case 2 -> HEARTH_TEMP_BELLOWS_K;
            case 3 -> HEARTH_TEMP_BLAZE_K;
            default -> HEARTH_TEMP_UNLIT_K;
        };
    }

    public static double hearthHeatingRate(int heatLevel, boolean holdingTongs) {
        double base = switch (Math.max(0, Math.min(3, heatLevel))) {
            case 1 -> 0.40D;
            case 2 -> 0.48D;
            case 3 -> 0.56D;
            default -> 0.0D;
        };
        if (base <= 0.0D) {
            return 0.0D;
        }
        return holdingTongs ? Math.min(0.68D, base + 0.08D) : base;
    }

    public static int hearthLightEmission(int heatLevel) {
        return switch (Math.max(0, Math.min(3, heatLevel))) {
            case 1 -> 10;
            case 2 -> 13;
            case 3 -> 15;
            default -> 0;
        };
    }

    /**
     * Determines whether an item can be placed onto a Forge Hearth or heated against a heat source.
     * Explicitly includes non-damageable forging billets (alloy_billet, damascus_billet) to prevent
     * cold-billet softlocks on hot-forging gates.
     */
    public static boolean isHearthHeatable(
            String itemId,
            boolean hasForgingState,
            boolean isForgeableBlank,
            boolean isDamageable
    ) {
        if (itemId != null) {
            String norm = itemId.trim().toLowerCase(Locale.ROOT);
            if (norm.equals("earth_forging:alloy_billet")
                    || norm.equals("earth_forging:damascus_billet")
                    || norm.equals("earth_forging:damascus_longsword")
                    || norm.equals("earth_forging:damascus_war_pick")
                    || norm.equals("earth_forging:forged_battleaxe")
                    || norm.equals("earth_forging:forged_dagger")
                    || norm.equals("earth_forging:forged_spear")) {
                return true;
            }
        }
        return hasForgingState || isForgeableBlank;
    }

    public static boolean shouldBurnBareHand(int temperatureK) {
        return temperatureK >= BARE_HAND_BURN_TEMP_K;
    }

    public static String thermalTierKey(int temperatureK) {
        if (temperatureK >= 1350) return "white_hot";
        if (temperatureK >= WorkshopBlocks.HOT_FORGE_MIN_TEMP_K) return "forging_hot";
        if (temperatureK >= 850) return "red_hot";
        if (temperatureK >= 500) return "warm";
        return "cold";
    }

    public static int computeAnvilRequiredHits(boolean isFolding, boolean isBladeForging, boolean isPommelRiveting) {
        if (isPommelRiveting) return ANVIL_POMMEL_HITS_REQUIRED;
        if (isBladeForging) return ANVIL_BLADE_HITS_REQUIRED;
        if (isFolding) return ANVIL_FOLD_HITS_REQUIRED;
        return 1;
    }

    /**
     * Computes real combat damage scaling for forged Damascus weapons based on ForgingState:
     * - Unforged stock (null state): 0.85x
     * - Unquenched soft steel: 0.75x penalty
     * - Quenched steel: 1.00x base + folding bonus (up to +0.20x) + honing/edge bonus (up to +0.15x)
     *   minus high residual stress penalty (up to -0.25x), clamped to [0.70x, 1.35x].
     */
    public static float computeDamascusDamageMultiplier(ForgingState state) {
        if (state == null) {
            return 0.85F;
        }
        if (!state.quenched()) {
            return 0.75F;
        }
        float mult = 1.00F;
        mult += Math.min(0.20F, Math.max(0, state.foldingCount()) * 0.025F);
        if (state.tempered()) {
            mult += 0.08F;
        }
        mult += Math.min(0.07F, Math.max(0, state.edgeStrikes()) * 0.01F);
        int stress = Math.max(0, state.structuralStress());
        if (stress > 50) {
            mult -= Math.min(0.25F, (stress - 50) * 0.004F);
        }
        return Math.max(0.70F, Math.min(1.35F, mult));
    }

    /**
     * Applies workshop tool precision damping (Forging Hammer and/or Smithing Tongs) to
     * an anvil strike outcome from {@link ForgingCraftEngine#strike(ForgingState, ForgingCraftEngine.StrikeZone)}.
     */
    public static ForgingState refineStrikeWithTools(
            ForgingState before,
            ForgingCraftEngine.StrikeOutcome rawOutcome,
            boolean hasForgingHammer,
            boolean hasSmithingTongs
    ) {
        if (rawOutcome == null || before == null) {
            return rawOutcome == null ? before : rawOutcome.nextState();
        }
        ForgingState raw = rawOutcome.nextState();
        int rawDelta = Math.max(0, raw.structuralStress() - before.structuralStress());
        if (rawDelta == 0 && !hasForgingHammer && !hasSmithingTongs) {
            return raw;
        }
        double stressFactor = 1.0D;
        if (hasForgingHammer) {
            stressFactor *= 0.60D;
        }
        if (hasSmithingTongs) {
            stressFactor *= 0.70D;
        }
        int dampedDelta = rawOutcome.crackedUntempered()
                ? Math.max(6, (int) Math.round(rawDelta * stressFactor))
                : (int) Math.round(rawDelta * stressFactor);
        int relievedStress = Math.max(0, Math.min(100, before.structuralStress() + dampedDelta));

        if (hasForgingHammer && !rawOutcome.coldWorked() && !rawOutcome.crackedUntempered() && before.temperatureK() >= 900) {
            relievedStress = Math.max(0, relievedStress - 2);
        }

        int preservedTemp = hasSmithingTongs
                ? Math.min(before.temperatureK(), raw.temperatureK() + 8)
                : raw.temperatureK();

        return new ForgingState(
                raw.alloyPermille(),
                preservedTemp,
                raw.spineStrikes(),
                raw.edgeStrikes(),
                raw.tipStrikes(),
                raw.quenched(),
                raw.quenchMedium(),
                raw.quenchSpiritPpm(),
                raw.tempered(),
                raw.temperCycles(),
                relievedStress,
                raw.foldingCount()
        );
    }

    public record HoneOutcome(boolean accepted, String reasonKey, int stressRemoved, ForgingState nextState) {}

    public static HoneOutcome honeWithWhetstone(ForgingState state) {
        if (state == null) {
            return new HoneOutcome(false, "msg.earth_forging.whetstone.not_forged", 0, null);
        }
        if (state.temperatureK() > 420) {
            return new HoneOutcome(false, "msg.earth_forging.whetstone.too_hot", 0, state);
        }
        if (!state.quenched()) {
            return new HoneOutcome(false, "msg.earth_forging.whetstone.needs_quench", 0, state);
        }
        int relief = state.tempered() ? 12 : 6;
        int nextStress = Math.max(0, state.structuralStress() - relief);
        int actualRemoved = state.structuralStress() - nextStress;
        int nextEdge = state.edgeStrikes() < 8 ? state.edgeStrikes() + 1 : state.edgeStrikes();
        if (actualRemoved == 0 && nextEdge == state.edgeStrikes()) {
            return new HoneOutcome(false, "msg.earth_forging.whetstone.already_honed", 0, state);
        }
        ForgingState next = new ForgingState(
                state.alloyPermille(),
                state.temperatureK(),
                state.spineStrikes(),
                nextEdge,
                state.tipStrikes(),
                state.quenched(),
                state.quenchMedium(),
                state.quenchSpiritPpm(),
                state.tempered(),
                state.temperCycles(),
                nextStress,
                state.foldingCount()
        );
        return new HoneOutcome(true, "msg.earth_forging.whetstone.honed", actualRemoved, next);
    }

    public static SolutionComposition solutionForTroughMedium(String mediumId) {
        if (mediumId == null) {
            return SolutionComposition.PURE_WATER_BUCKET;
        }
        return switch (mediumId.trim().toLowerCase(Locale.ROOT)) {
            case "brine" -> SolutionComposition.singleSolute("minecraft:water", SubstanceRegistry.SALT, 180, 1000, 293);
            case "oil" -> SolutionComposition.singleSolute("minecraft:water", SubstanceRegistry.CRUDE_OIL, 240, 1000, 305);
            case "spirit_spring" -> SolutionComposition.singleSolute("minecraft:water", SubstanceRegistry.SPIRIT_QI, 320, 1000, 293);
            case "liquid_aether" -> SolutionComposition.singleSolute("minecraft:water", "earth_magic:liquid_aether", 300, 1000, 293);
            case "holy_water" -> SolutionComposition.singleSolute("minecraft:water", "earth_theology:holy_water", 280, 1000, 293);
            case "resonant_flux" -> SolutionComposition.singleSolute("minecraft:water", SubstanceRegistry.RESONANT_FLUX, 260, 1000, 293);
            case "lava" -> new SolutionComposition("minecraft:lava", java.util.Map.of(), 1000, 1300);
            default -> SolutionComposition.PURE_WATER_BUCKET;
        };
    }

    public static String inferTroughMedium(SolutionComposition comp) {
        if (comp == null) {
            return "water";
        }
        if ("minecraft:lava".equals(comp.solventId())) {
            return "lava";
        }
        if (comp.concentrationOf(SubstanceRegistry.RESONANT_FLUX) >= 15) return "resonant_flux";
        if (comp.concentrationOf(SubstanceRegistry.SPIRIT_QI) >= 20) return "spirit_spring";
        if (comp.concentrationOf("earth_magic:liquid_aether") >= 20) return "liquid_aether";
        if (comp.concentrationOf("earth_theology:holy_water") >= 20) return "holy_water";
        if (comp.concentrationOf(SubstanceRegistry.CRUDE_OIL) >= 20) return "oil";
        if (comp.concentrationOf(SubstanceRegistry.SALT) >= 20) return "brine";
        return "water";
    }

    public static final int RINSED_TEMP_K = 310;

    /**
     * Allows rinsing an already-quenched hot blade (for example, a Lava-quenched blade resting at 820 K)
     * in a non-lava filled Quench Trough to safely cool it to 310 K without overwriting its quench medium trait.
     */
    public static boolean canRinseCool(ForgingState state, String troughMedium) {
        if (state == null || !state.quenched() || state.temperatureK() <= WorkshopBlocks.GRINDSTONE_MAX_TEMP_K) {
            return false;
        }
        if (troughMedium == null) {
            return false;
        }
        String norm = troughMedium.trim().toLowerCase(Locale.ROOT);
        return !norm.isEmpty() && !"empty".equals(norm) && !"lava".equals(norm);
    }

    public static int coolTempBy(int currentTempK, int deltaK, int floorTempK) {
        if (currentTempK <= floorTempK) {
            return currentTempK;
        }
        return Math.max(floorTempK, currentTempK - Math.max(1, deltaK));
    }
}
