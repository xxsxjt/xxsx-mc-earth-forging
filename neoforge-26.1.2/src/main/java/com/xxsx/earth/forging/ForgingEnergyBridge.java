package com.xxsx.earth.forging;

import com.xxsx.earth.core.api.v1.EarthCoreApi;
import com.xxsx.earth.core.engineering.BoilerHeatSourceSpec;
import com.xxsx.earth.core.sociology.CivicGuildSpec;
import com.xxsx.earth.core.compat.ThirdPartyCompatSpec;
import com.xxsx.earth.core.energy.ContextualEnergyInteraction;
import com.xxsx.earth.core.energy.EnergyRegistry;
import com.xxsx.earth.core.matter.ItemSubstanceRegistry;
import com.xxsx.earth.core.matter.MatterMixture;
import com.xxsx.earth.core.matter.SubstancePhase;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Registers Earth: Forging's billet substance profile, hearth thermal-work interaction,
 * and opt-in third-party metallurgy soft-compat profiles into {@code earth_core}.
 */
public final class ForgingEnergyBridge {
    public static final String ALLOY_BILLET_ITEM_ID = "earth_forging:alloy_billet";
    public static final String HEARTH_THERMAL_WORK_ID = "earth_forging:forge_hearth_thermal_work";
    public static final String COMPAT_TETRA_ID = "earth_forging:compat_tetra";
    public static final String COMPAT_TCONSTRUCT_ID = "earth_forging:compat_tconstruct";
    public static final String COMPAT_CREATE_PRESS_ID = "earth_forging:compat_create_mechanical_press";

    private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);

    private ForgingEnergyBridge() {}

    public static void register() {
        if (!REGISTERED.compareAndSet(false, true)) {
            return;
        }
        // Standard steel-ready alloy billet registered as a forgeable blank in EarthCore SPI
        EarthCoreApi.itemSubstances().register(new ItemSubstanceRegistry.ItemSubstanceProfile(
                ALLOY_BILLET_ITEM_ID,
                new MatterMixture(
                        SubstancePhase.SOLID,
                        Map.of("earth_core:iron", 988_000L, "earth_core:carbon", 12_000L),
                        293
                ),
                null,
                0,
                true,
                160,
                true
        ));

        // Thermal-to-mechanical plastic deformation coupling inside a hot forge hearth
        EarthCoreApi.energyInteractions().register(new ContextualEnergyInteraction(
                HEARTH_THERMAL_WORK_ID,
                EnergyRegistry.THERMAL_HEAT_ID,
                EnergyRegistry.MECHANICAL_WORK_ID,
                "forge_hearth_plastic_deformation",
                "energy_interaction.earth_forging.hearth_thermal_work",
                (consumed, ctx) -> {
                    if (!ctx.environmentTags().contains("forge_hearth")) {
                        return 0L;
                    }
                    return Math.max(0L, Math.round(consumed * 0.72D * ctx.couplingEfficiency()));
                }
        ));

        // Soft-compat profiles for major third-party smithing / industrial mods (zero hard deps)
        EarthCoreApi.thirdPartyCompat().register(new ThirdPartyCompatSpec(
                COMPAT_TETRA_ID,
                "tetra",
                EarthForging.MODID,
                "metallurgy",
                "compat.earth_forging.tetra",
                Set.of("modular_blade_forging_state", "hammer_tier_bridge", "quench_medium_traits")
        ));
        EarthCoreApi.thirdPartyCompat().register(new ThirdPartyCompatSpec(
                COMPAT_TCONSTRUCT_ID,
                "tconstruct",
                EarthForging.MODID,
                "metallurgy",
                "compat.earth_forging.tconstruct",
                Set.of("smeltery_alloy_import", "forging_state_trait_bridge", "cross_domain_quench")
        ));
        EarthCoreApi.thirdPartyCompat().register(new ThirdPartyCompatSpec(
                COMPAT_CREATE_PRESS_ID,
                "create",
                EarthForging.MODID,
                "metallurgy",
                "compat.earth_forging.create_press",
                Set.of("mechanical_press_planishing", "blaze_burner_hearth_heat")
        ));

        // Stage 7 v0.2.0: Damascus billet profile + Engineering boiler heat source + Sociology Blacksmiths Guild
        EarthCoreApi.itemSubstances().register(new ItemSubstanceRegistry.ItemSubstanceProfile(
                "earth_forging:damascus_billet",
                new MatterMixture(
                        SubstancePhase.SOLID,
                        Map.of("earth_core:iron", 968_000L, "earth_core:carbon", 16_000L, "earth_core:manganese", 16_000L),
                        293
                ),
                null, 0, true, 180, true
        ));
        EarthCoreApi.engineering().registerHeatSource(new BoilerHeatSourceSpec(
                "earth_forging:forge_hearth",
                "earth_forging",
                1850.0,
                1450.0,
                false,
                "Forced-air blacksmith forge hearth suitable for driving high-pressure steam boilers"
        ));
        EarthCoreApi.sociology().registerGuild(new CivicGuildSpec(
                "earth_forging:blacksmiths_guild",
                "earth_forging",
                "Master Smiths & Metallurgists Guild",
                "FRG",
                1.30,
                "Civic guild commissioning Damascus weapons, alloy billets, and masterwork tools"
        ));
    }
}
