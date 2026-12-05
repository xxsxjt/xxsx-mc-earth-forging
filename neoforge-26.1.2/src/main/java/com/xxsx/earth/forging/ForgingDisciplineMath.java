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
        // Forging hammer on hot clean strikes actively anneals 2 points of legacy micro-stress
        if (hasForgingHammer && !rawOutcome.coldWorked() && !rawOutcome.crackedUntempered() && before.temperatureK() >= 900) {
            relievedStress = Math.max(0, relievedStress - 2);
        }
        // Smithing tongs slow conductive heat loss on the anvil face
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

    /**
     * Honing a cool, quenched/tempered workpiece on a Whetstone removes residual surface stress
     * and sharpens the edge geometry safely without risking thermal shock.
     */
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

    /**
     * Maps a QuenchTrough medium ID into a standardized {@link SolutionComposition} compatible with
     * {@link ForgingCraftEngine#quench(ForgingState, SolutionComposition, boolean)}.
     */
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

    /**
     * Infers the best workshop quench trough medium from an incoming liquid container's
     * {@link SolutionComposition}.
     */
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
}
