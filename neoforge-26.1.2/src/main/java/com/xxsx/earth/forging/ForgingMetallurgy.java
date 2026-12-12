package com.xxsx.earth.forging;

import com.xxsx.earth.core.forging.ForgingState;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure composition-driven metallurgy engine for Earth: Forging v0.8.0.
 *
 * <p>Replaces fixed Damascus templates with real multi-element crucible blending,
 * 9 physical alloy phases with distinct forging windows and colors, dynamic incandescent
 * tint calculation, alloy-by-quench resonance, and zone-weighted combat profiles.</p>
 */
public final class ForgingMetallurgy {

    public static final int MAX_CRUCIBLE_CHARGES = 6;

    public enum AlloyClass {
        WROUGHT_IRON("wrought_iron", 860, 1020, 1320, 0xFFC4CCD4, 0.94F, 1.05F, 0.00F),
        MILD_STEEL("mild_steel", 920, 1080, 1380, 0xFFD0D8E2, 1.04F, 1.12F, 0.02F),
        HIGH_CARBON_STEEL("high_carbon_steel", 980, 1120, 1420, 0xFF9AA6B8, 1.16F, 1.06F, 0.08F),
        DAMASCUS_STEEL("damascus_steel", 1000, 1140, 1440, 0xFFAEB9C9, 1.24F, 1.25F, 0.02F),
        CAST_IRON("cast_iron", 900, 1000, 1220, 0xFF6B727E, 1.08F, 0.62F, 0.26F),
        BRONZE("bronze", 780, 840, 1100, 0xFFD49654, 1.00F, 1.18F, 0.00F),
        GILDED_ALLOY("gilded_alloy", 820, 900, 1180, 0xFFF2C95A, 1.08F, 1.04F, 0.02F),
        NETHERITE_METEOR("netherite_meteor", 1220, 1320, 1620, 0xFF62535E, 1.34F, 1.38F, 0.04F),
        SPIRIT_ALLOY("spirit_alloy", 940, 1060, 1360, 0xFF9CC4EE, 1.20F, 1.16F, 0.04F);

        private final String id;
        private final int minForgeTempK;
        private final int sweetMinK;
        private final int sweetMaxK;
        private final int baseTintArgb;
        private final float damageFactor;
        private final float toughnessFactor;
        private final float baseBrittleness;

        AlloyClass(String id, int minForgeTempK, int sweetMinK, int sweetMaxK,
                   int baseTintArgb, float damageFactor, float toughnessFactor, float baseBrittleness) {
            this.id = id;
            this.minForgeTempK = minForgeTempK;
            this.sweetMinK = sweetMinK;
            this.sweetMaxK = sweetMaxK;
            this.baseTintArgb = baseTintArgb;
            this.damageFactor = damageFactor;
            this.toughnessFactor = toughnessFactor;
            this.baseBrittleness = baseBrittleness;
        }

        public String id() { return id; }
        public String translationKey() { return "alloy.earth_forging." + id; }
        public int minForgeTempK() { return minForgeTempK; }
        public int sweetMinK() { return sweetMinK; }
        public int sweetMaxK() { return sweetMaxK; }
        public int baseTintArgb() { return baseTintArgb; }
        public float damageFactor() { return damageFactor; }
        public float toughnessFactor() { return toughnessFactor; }
        public float baseBrittleness() { return baseBrittleness; }

        public boolean isSweetSpot(int tempK) {
            return tempK >= sweetMinK && tempK <= sweetMaxK;
        }

        public boolean isOverheated(int tempK) {
            return tempK > sweetMaxK + 130;
        }
    }

    public record CombatProfile(
            AlloyClass alloyClass,
            float damageMultiplier,
            float armorPierceBonus,
            float durabilitySaveChance,
            float brittleChipChance,
            float arcanePulseDamage,
            String resonanceKey
    ) {
        public boolean hasResonance() {
            return resonanceKey != null && !resonanceKey.isBlank();
        }
    }

    private record ElementCharge(Map<String, Integer> weights, boolean requiresHighHeat) {}

    private ForgingMetallurgy() {}

    /**
     * Returns whether an item identifier can be charged into a crucible or folded into an alloy on the anvil.
     */
    public static boolean isCrucibleIngredient(String itemId) {
        return ingredientProfile(itemId) != null;
    }

    /**
     * Returns whether an ingredient requires white-hot crucible smelting (HEAT == 3) unless Gold flux is present.
     */
    public static boolean requiresWhiteHeatWithoutGold(List<String> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) return false;
        boolean needsWhite = false;
        boolean hasGold = false;
        for (String id : itemIds) {
            ElementCharge profile = ingredientProfile(id);
            if (profile != null) {
                if (profile.requiresHighHeat()) needsWhite = true;
                if (profile.weights().getOrDefault("au", 0) > 0) hasGold = true;
            }
        }
        return needsWhite && !hasGold;
    }

    /**
     * Computes a mass-conserving permille alloy map (sum == 1000) from 1..6 crucible ingredient item IDs.
     *
     * <p>Carbon uptake uses realistic metallurgical mass fractions:
     * <ul>
     *   <li>1 Iron + 1 Coal -> ~1.2% C (High-Carbon Tool Steel)</li>
     *   <li>3 Iron + 1 Coal -> ~0.4% C (Mild Steel)</li>
     *   <li>1 Iron + 2 Coal -> ~2.4% C (Brittle Cast Iron)</li>
     * </ul></p>
     */
    public static Map<String, Integer> computeCrucibleAlloy(List<String> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return Map.of("fe", 1000);
        }
        Map<String, Double> mass = new LinkedHashMap<>();
        int count = Math.min(MAX_CRUCIBLE_CHARGES, itemIds.size());
        for (int i = 0; i < count; i++) {
            ElementCharge charge = ingredientProfile(itemIds.get(i));
            if (charge == null) continue;
            for (Map.Entry<String, Integer> e : charge.weights().entrySet()) {
                mass.merge(e.getKey(), e.getValue().doubleValue(), Double::sum);
            }
        }
        if (mass.isEmpty()) {
            return Map.of("fe", 1000);
        }
        return normalizeToPermille(mass);
    }

    /**
     * Folds a single additive item into an existing alloy composition on the smithing anvil.
     * Flux powder purifies excess carbon / slag slightly while adding trace manganese;
     * real alloy ingredients shift the elemental composition smoothly without erasing base metal.
     */
    public static Map<String, Integer> foldIngredientIntoAlloy(Map<String, Integer> existing, String itemId) {
        Map<String, Double> mass = new LinkedHashMap<>();
        if (existing == null || existing.isEmpty()) {
            mass.put("fe", 1000.0D);
        } else {
            for (Map.Entry<String, Integer> e : existing.entrySet()) {
                String elem = canonicalElement(e.getKey());
                if (e.getValue() != null && e.getValue() > 0) {
                    mass.merge(elem, e.getValue().doubleValue(), Double::sum);
                }
            }
        }
        if (mass.isEmpty()) {
            mass.put("fe", 1000.0D);
        }
        String normId = normalizeItemId(itemId);
        if ("earth_forging:flux_powder".equals(normId)) {
            // Flux decarburizes overly brittle cast iron slightly and adds refining manganese
            double c = mass.getOrDefault("c", 0.0D);
            if (c > 18.0D) {
                mass.put("c", Math.max(12.0D, c - 6.0D));
            }
            mass.merge("mn", 8.0D, Double::sum);
            return normalizeToPermille(mass);
        }
        ElementCharge add = ingredientProfile(normId);
        if (add == null) {
            return normalizeToPermille(mass);
        }
        // Folding adds ~28% of a crucible charge weight to a 1000-unit billet
        for (Map.Entry<String, Integer> e : add.weights().entrySet()) {
            double contribution = "c".equals(e.getKey())
                    ? e.getValue() * 0.65D
                    : e.getValue() * 0.28D;
            mass.merge(e.getKey(), contribution, Double::sum);
        }
        return normalizeToPermille(mass);
    }

    /**
     * Classifies any ForgingState into one of 9 physical AlloyClasses based on real elemental ratios & fold count.
     */
    public static AlloyClass classify(ForgingState state) {
        if (state == null || state.alloyPermille().isEmpty()) {
            return AlloyClass.WROUGHT_IRON;
        }
        return classify(state.alloyPermille(), state.foldingCount());
    }

    public static AlloyClass classify(Map<String, Integer> alloyPermille, int foldingCount) {
        if (alloyPermille == null || alloyPermille.isEmpty()) {
            return AlloyClass.WROUGHT_IRON;
        }
        int total = 0;
        int fe = 0, c = 0, cu = 0, au = 0, netherite = 0, spirit = 0;
        for (Map.Entry<String, Integer> e : alloyPermille.entrySet()) {
            int v = Math.max(0, e.getValue() == null ? 0 : e.getValue());
            total += v;
            String k = canonicalElement(e.getKey());
            switch (k) {
                case "fe" -> fe += v;
                case "c" -> c += v;
                case "cu", "sn" -> cu += v;
                case "au" -> au += v;
                case "netherite", "ancient_debris" -> netherite += v;
                case "quartz", "amethyst", "spirit_qi", "diamond", "echo", "lapis", "aether", "redstone" -> spirit += v;
                default -> {}
            }
        }
        if (total <= 0) {
            return AlloyClass.WROUGHT_IRON;
        }
        double netheritePct = (netherite * 100.0D) / total;
        double spiritPct = (spirit * 100.0D) / total;
        double cuPct = (cu * 100.0D) / total;
        double auPct = (au * 100.0D) / total;
        double cPct = (c * 100.0D) / total;

        if (netheritePct >= 10.0D) {
            return AlloyClass.NETHERITE_METEOR;
        }
        if (spiritPct >= 12.0D) {
            return AlloyClass.SPIRIT_ALLOY;
        }
        if (cuPct >= 42.0D) {
            return AlloyClass.BRONZE;
        }
        if (auPct >= 15.0D) {
            return AlloyClass.GILDED_ALLOY;
        }
        if (cPct > 1.80D) {
            return AlloyClass.CAST_IRON;
        }
        // Damascus is earned through pattern-welding folds (>= 4) on forgeable steel/iron!
        if (foldingCount >= 4 && fe * 100.0D / total >= 50.0D && cPct >= 0.25D) {
            return AlloyClass.DAMASCUS_STEEL;
        }
        if (cPct >= 0.85D) {
            return AlloyClass.HIGH_CARBON_STEEL;
        }
        if (cPct >= 0.25D) {
            return AlloyClass.MILD_STEEL;
        }
        return AlloyClass.WROUGHT_IRON;
    }

    /**
     * Computes dynamic ARGB tint for rendering billets & forged weapon blades.
     * Blends the real alloy's metallic hue with incandescent orange-gold heat glow above 860 K.
     */
    public static int computeAlloyTintArgb(ForgingState state) {
        AlloyClass cls = classify(state);
        int base = cls.baseTintArgb();
        if (state == null) {
            return base;
        }
        int tempK = state.temperatureK();
        if (tempK < 860) {
            return base;
        }
        float heatRatio = Math.min(1.0F, (tempK - 860.0F) / 720.0F);
        int glow = tempK >= 1460 ? 0xFFFFF0A8 : (tempK >= 1150 ? 0xFFFF9C38 : 0xFFE8521E);
        return blendArgb(base, glow, heatRatio * 0.72F);
    }

    /**
     * Evaluates full physical combat profile combining Alloy Phase, Quench/Temper/Stress,
     * Spine/Edge/Tip hammering balance, Alloy x Quench resonance, and Brittleness.
     */
    public static CombatProfile evaluateCombatProfile(ForgingState state) {
        AlloyClass cls = classify(state);
        if (state == null) {
            return new CombatProfile(cls, 0.85F, 0.0F, 0.0F, 0.0F, 0.0F, "");
        }
        float baseMult = ForgingDisciplineMath.computeDamascusDamageMultiplier(state);
        float mult = baseMult * cls.damageFactor();

        String medium = state.quenched() ? state.quenchMedium() : "none";
        String resonanceKey = resolveResonanceKey(cls, medium);
        float arcanePulse = 0.0F;
        if (!resonanceKey.isEmpty()) {
            mult += 0.10F;
            if ("spirit_resonance".equals(resonanceKey)) {
                arcanePulse = 2.5F + Math.min(2.5F, state.tipStrikes() * 0.35F);
            } else if ("infernal_resonance".equals(resonanceKey)) {
                arcanePulse = 1.5F;
            } else if ("holy_resonance".equals(resonanceKey)) {
                arcanePulse = 1.8F;
            }
        } else if (cls == AlloyClass.SPIRIT_ALLOY && state.quenched()) {
            arcanePulse = 1.2F + Math.min(1.5F, state.tipStrikes() * 0.25F);
        }

        // Tip strikes -> armor piercing (up to +26% against armored foes)
        float armorPierce = Math.min(0.26F, Math.max(0, state.tipStrikes()) * 0.025F
                + (cls == AlloyClass.NETHERITE_METEOR ? 0.06F : 0.0F));

        // Spine strikes & alloy toughness -> durability save chance (up to 42%)
        float durSave = Math.min(0.42F, Math.max(0.0F,
                state.spineStrikes() * 0.028F * cls.toughnessFactor() + (state.tempered() ? 0.08F : 0.0F)));

        // Brittleness risk: Cast Iron or untempered high-carbon/stressed quenched blades can chip
        float brittle = cls.baseBrittleness();
        if (state.quenched() && !state.tempered()) {
            brittle += 0.10F;
        }
        if (state.structuralStress() > 55) {
            brittle += Math.min(0.18F, (state.structuralStress() - 55) * 0.004F);
        }
        if (state.tempered()) {
            brittle = Math.max(0.0F, brittle - (0.14F + Math.min(3, state.temperCycles()) * 0.04F));
        }
        brittle = Math.max(0.0F, Math.min(0.45F, brittle));

        mult = Math.max(0.65F, Math.min(1.65F, mult));
        return new CombatProfile(cls, mult, armorPierce, durSave, brittle, arcanePulse, resonanceKey);
    }

    public static String resolveResonanceKey(AlloyClass cls, String quenchMedium) {
        if (cls == null || quenchMedium == null || "none".equals(quenchMedium) || "empty".equals(quenchMedium)) {
            return "";
        }
        return switch (cls) {
            case NETHERITE_METEOR -> "lava".equals(quenchMedium) ? "infernal_resonance" : "";
            case GILDED_ALLOY -> "holy_water".equals(quenchMedium) ? "holy_resonance" : "";
            case SPIRIT_ALLOY -> ("spirit_spring".equals(quenchMedium)
                    || "liquid_aether".equals(quenchMedium)
                    || "resonant_flux".equals(quenchMedium)) ? "spirit_resonance" : "";
            case HIGH_CARBON_STEEL, DAMASCUS_STEEL -> "oil".equals(quenchMedium) ? "silken_edge" : "";
            case BRONZE -> "brine".equals(quenchMedium) ? "sea_hardened" : "";
            default -> "";
        };
    }

    /**
     * Formats top 3 elements for concise HUD / tooltip display, e.g. "Fe 97.6% · C 1.2% · Mn 1.2%".
     */
    public static String formatTopFormula(Map<String, Integer> permille) {
        if (permille == null || permille.isEmpty()) {
            return "Fe 100.0%";
        }
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(permille.entrySet());
        sorted.sort(Comparator.comparingInt((Map.Entry<String, Integer> e) -> e.getValue() == null ? 0 : e.getValue()).reversed());
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (Map.Entry<String, Integer> e : sorted) {
            if (shown >= 3) break;
            int val = e.getValue() == null ? 0 : e.getValue();
            if (val <= 0) continue;
            if (shown > 0) sb.append(" · ");
            sb.append(elementSymbol(canonicalElement(e.getKey())))
              .append(' ')
              .append(String.format(Locale.ROOT, "%.1f%%", val / 10.0D));
            shown++;
        }
        return sb.length() == 0 ? "Fe 100.0%" : sb.toString();
    }

    public static String elementSymbol(String elem) {
        return switch (canonicalElement(elem)) {
            case "fe" -> "Fe";
            case "c" -> "C";
            case "cu" -> "Cu";
            case "sn" -> "Sn";
            case "au" -> "Au";
            case "mn" -> "Mn";
            case "netherite", "ancient_debris" -> "Nt";
            case "quartz" -> "Si";
            case "amethyst" -> "Am";
            case "spirit_qi" -> "Qi";
            case "diamond" -> "Dm";
            case "echo" -> "Ec";
            case "lapis" -> "Lp";
            case "redstone" -> "Rs";
            case "blaze" -> "Bz";
            case "aether" -> "Ae";
            case "ni" -> "Ni";
            case "ag" -> "Ag";
            default -> elem.length() <= 3 ? elem.toUpperCase(Locale.ROOT) : elem.substring(0, 3).toUpperCase(Locale.ROOT);
        };
    }

    public static String canonicalElement(String raw) {
        if (raw == null || raw.isBlank()) return "fe";
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.contains(":")) {
            s = s.substring(s.indexOf(':') + 1);
        }
        return switch (s) {
            case "iron", "fe" -> "fe";
            case "carbon", "coal", "charcoal", "c" -> "c";
            case "copper", "cu" -> "cu";
            case "tin", "sn" -> "sn";
            case "gold", "au" -> "au";
            case "manganese", "mn" -> "mn";
            case "nickel", "ni" -> "ni";
            case "silver", "ag" -> "ag";
            case "netherite", "netherite_scrap", "ancient_debris" -> "netherite";
            default -> s;
        };
    }

    private static String normalizeItemId(String itemId) {
        if (itemId == null) return "";
        String s = itemId.trim().toLowerCase(Locale.ROOT);
        return s.contains(":") ? s : "minecraft:" + s;
    }

    private static ElementCharge ingredientProfile(String rawId) {
        String id = normalizeItemId(rawId);
        return switch (id) {
            case "minecraft:iron_ingot", "minecraft:raw_iron" -> new ElementCharge(Map.of("fe", 1000), false);
            case "minecraft:iron_nugget" -> new ElementCharge(Map.of("fe", 220), false);
            case "minecraft:coal", "minecraft:charcoal" -> new ElementCharge(Map.of("c", 12), false);
            case "minecraft:copper_ingot", "minecraft:raw_copper" -> new ElementCharge(Map.of("cu", 940, "sn", 60), false);
            case "minecraft:gold_ingot", "minecraft:raw_gold" -> new ElementCharge(Map.of("au", 1000), false);
            case "minecraft:gold_nugget" -> new ElementCharge(Map.of("au", 220), false);
            case "minecraft:netherite_scrap", "minecraft:ancient_debris" -> new ElementCharge(Map.of("netherite", 420, "fe", 320, "c", 10), true);
            case "minecraft:netherite_ingot" -> new ElementCharge(Map.of("netherite", 520, "au", 380, "c", 10), true);
            case "minecraft:quartz" -> new ElementCharge(Map.of("quartz", 420), false);
            case "minecraft:amethyst_shard" -> new ElementCharge(Map.of("amethyst", 450), false);
            case "minecraft:lapis_lazuli" -> new ElementCharge(Map.of("lapis", 360), false);
            case "minecraft:redstone" -> new ElementCharge(Map.of("redstone", 320), false);
            case "minecraft:diamond" -> new ElementCharge(Map.of("diamond", 460, "c", 12), false);
            case "minecraft:blaze_powder" -> new ElementCharge(Map.of("blaze", 260, "c", 8), false);
            case "minecraft:echo_shard" -> new ElementCharge(Map.of("echo", 520), false);
            case "earth_forging:flux_powder" -> new ElementCharge(Map.of("mn", 35), false);
            default -> {
                if (id.startsWith("earth_")) {
                    if (id.contains("tin")) yield new ElementCharge(Map.of("sn", 950), false);
                    if (id.contains("nickel")) yield new ElementCharge(Map.of("ni", 950), false);
                    if (id.contains("manganese")) yield new ElementCharge(Map.of("mn", 900), false);
                    if (id.contains("silver")) yield new ElementCharge(Map.of("ag", 950), false);
                    if (id.contains("spirit") || id.contains("jade") || id.contains("qi")) yield new ElementCharge(Map.of("spirit_qi", 500), false);
                    if (id.contains("aether") || id.contains("mana") || id.contains("rune")) yield new ElementCharge(Map.of("aether", 500), false);
                    if (id.contains("steel")) yield new ElementCharge(Map.of("fe", 988, "c", 12), false);
                    if (id.contains("bronze")) yield new ElementCharge(Map.of("cu", 860, "sn", 140), false);
                }
                yield null;
            }
        };
    }

    private static Map<String, Integer> normalizeToPermille(Map<String, Double> weights) {
        double total = 0.0D;
        for (double v : weights.values()) {
            if (v > 0.0D) total += v;
        }
        if (total <= 0.0D) {
            return Map.of("fe", 1000);
        }
        Map<String, Integer> result = new LinkedHashMap<>();
        int sum = 0;
        String largestKey = null;
        int largestVal = -1;
        for (Map.Entry<String, Double> e : weights.entrySet()) {
            if (e.getValue() <= 0.0D) continue;
            int perm = Math.max(1, (int) Math.round((e.getValue() / total) * 1000.0D));
            result.put(e.getKey(), perm);
            sum += perm;
            if (perm > largestVal) {
                largestVal = perm;
                largestKey = e.getKey();
            }
        }
        if (largestKey != null && sum != 1000) {
            int adjusted = Math.max(1, result.get(largestKey) + (1000 - sum));
            result.put(largestKey, adjusted);
        }
        return result;
    }

    private static int blendArgb(int a, int b, float t) {
        float clamped = Math.max(0.0F, Math.min(1.0F, t));
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = Math.round(ar + (br - ar) * clamped);
        int g = Math.round(ag + (bg - ag) * clamped);
        int bl = Math.round(ab + (bb - ab) * clamped);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    public static String recommendedQuenchMedium(AlloyClass cls) {
        if (cls == null) return "oil";
        return switch (cls) {
            case NETHERITE_METEOR -> "lava";
            case GILDED_ALLOY -> "holy_water";
            case SPIRIT_ALLOY -> "spirit_spring";
            case BRONZE -> "brine";
            case HIGH_CARBON_STEEL, DAMASCUS_STEEL, MILD_STEEL, CAST_IRON -> "oil";
            default -> "water";
        };
    }

    public enum NextStep {
        HEAT_BILLET("heat_billet"),
        FORGE_ON_ANVIL("forge_on_anvil"),
        REHEAT_FOR_QUENCH("reheat_for_quench"),
        QUENCH_NOW("quench_now"),
        RINSE_COOL_LAVA("rinse_cool_lava"),
        TEMPER_ON_HEARTH("temper_on_hearth"),
        GRIND_OR_POMMEL("grind_or_pommel"),
        MASTERWORK_DONE("masterwork_done");

        private final String id;
        NextStep(String id) { this.id = id; }
        public String translationKey() { return "tooltip.earth_forging.next_step." + id; }
    }

    public static NextStep evaluateNextStep(ForgingState state, boolean isWeapon) {
        if (state == null) {
            return isWeapon ? NextStep.REHEAT_FOR_QUENCH : NextStep.HEAT_BILLET;
        }
        AlloyClass cls = classify(state);
        if (!isWeapon) {
            return state.temperatureK() >= cls.minForgeTempK() ? NextStep.FORGE_ON_ANVIL : NextStep.HEAT_BILLET;
        }
        if (!state.quenched()) {
            return state.temperatureK() >= 900 ? NextStep.QUENCH_NOW : NextStep.REHEAT_FOR_QUENCH;
        }
        CombatProfile prof = evaluateCombatProfile(state);
        if (!state.tempered() || prof.brittleChipChance() >= 0.08F) {
            // Lava-quenched blades (~820 K) exceed the 450-660 K safe temper band; rinse-cool first
            if (state.temperatureK() > 660) {
                return NextStep.RINSE_COOL_LAVA;
            }
            return NextStep.TEMPER_ON_HEARTH;
        }
        if (state.structuralStress() > 25) {
            if (state.temperatureK() > WorkshopBlocks.GRINDSTONE_MAX_TEMP_K) {
                return NextStep.RINSE_COOL_LAVA;
            }
            return NextStep.GRIND_OR_POMMEL;
        }
        return NextStep.MASTERWORK_DONE;
    }
}
