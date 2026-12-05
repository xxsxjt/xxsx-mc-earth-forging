package com.xxsx.earth.forging;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Curated alloy & craftsmanship grading catalog for Earth: Forging v0.2.0.
 */
public final class ForgingAlloyCatalog {
    public enum CraftGrade {
        CRUDE(0.95, 0.90),
        TEMPERED(1.08, 1.15),
        FOLDED(1.18, 1.30),
        MASTERWORK(1.30, 1.50),
        LEGENDARY(1.45, 1.80);

        public final double damageMultiplier;
        public final double durabilityMultiplier;

        CraftGrade(double damageMultiplier, double durabilityMultiplier) {
            this.damageMultiplier = damageMultiplier;
            this.durabilityMultiplier = durabilityMultiplier;
        }
    }

    public record AlloyRecipeSpec(
            String id,
            String displayName,
            List<String> components,
            int minTempKelvin,
            int targetFoldLayers,
            String preferredQuench,
            String crossModSynergy
    ) {}

    private static final Map<String, AlloyRecipeSpec> ALLOYS = new LinkedHashMap<>();

    static {
        put(new AlloyRecipeSpec("high_carbon_steel", "High-Carbon Tool Steel",
                List.of("iron", "carbon"), 1260, 4, "oil", "earth_core"));
        put(new AlloyRecipeSpec("damascus_steel", "Damascus Pattern-Welded Steel",
                List.of("iron", "carbon", "manganese", "flux_powder"), 1480, 12, "oil", "earth_chemistry"));
        put(new AlloyRecipeSpec("netherite_gilded", "Netherite-Gilded Composite",
                List.of("ancient_debris", "gold", "carbon"), 1720, 8, "lava", "minecraft"));
        put(new AlloyRecipeSpec("spirit_xuan_iron", "Spirit-Infused Xuan-Iron",
                List.of("iron", "spirit_qi", "refined_flux"), 1480, 10, "spirit_spring", "earth_xuanxue"));
        put(new AlloyRecipeSpec("aether_brass", "Aether-Tempered Arcane Brass",
                List.of("copper", "gold", "liquid_aether"), 1320, 6, "liquid_aether", "earth_magic"));
        put(new AlloyRecipeSpec("consecrated_silver_steel", "Consecrated Silver-Steel",
                List.of("iron", "gold", "holy_water"), 1420, 8, "holy_water", "earth_theology"));
    }

    private static void put(AlloyRecipeSpec spec) {
        ALLOYS.put(spec.id(), spec);
    }

    private ForgingAlloyCatalog() {}

    public static Collection<AlloyRecipeSpec> all() {
        return Collections.unmodifiableCollection(ALLOYS.values());
    }

    public static Optional<AlloyRecipeSpec> find(String id) {
        return Optional.ofNullable(ALLOYS.get(id));
    }

    /**
     * Evaluates craftsmanship grade from fold layers, quench status, remaining internal stress, and pommel/grindstone finishing.
     */
    public static CraftGrade evaluateGrade(int foldLayers, boolean quenched, int stressPercent, boolean honed, boolean balancedPommel) {
        int score = 0;
        if (foldLayers >= 4) score += 20;
        if (foldLayers >= 10) score += 20;
        if (quenched) score += 20;
        if (stressPercent <= 20) score += 20;
        else if (stressPercent >= 60) score -= 25;
        if (honed) score += 15;
        if (balancedPommel) score += 15;

        if (score >= 95) return CraftGrade.LEGENDARY;
        if (score >= 75) return CraftGrade.MASTERWORK;
        if (score >= 55) return CraftGrade.FOLDED;
        if (score >= 30) return CraftGrade.TEMPERED;
        return CraftGrade.CRUDE;
    }
}
