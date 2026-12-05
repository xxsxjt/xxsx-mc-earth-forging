package com.xxsx.earth.forging;

import static org.junit.jupiter.api.Assertions.*;

import com.xxsx.earth.core.api.v1.EarthCoreApi;
import com.xxsx.earth.core.component.SolutionComposition;
import com.xxsx.earth.core.forging.ForgingCraftEngine;
import com.xxsx.earth.core.forging.ForgingState;
import com.xxsx.earth.core.forging.StrikeZone;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ForgingDisciplineMathTest {

    @Test
    void hearthThermalTiersProgressMonotonically() {
        assertEquals(293, ForgingDisciplineMath.hearthTemperatureK(0));
        assertEquals(1260, ForgingDisciplineMath.hearthTemperatureK(1));
        assertEquals(1480, ForgingDisciplineMath.hearthTemperatureK(2));
        assertEquals(1720, ForgingDisciplineMath.hearthTemperatureK(3));
        assertTrue(ForgingDisciplineMath.hearthHeatingRate(2, true) > ForgingDisciplineMath.hearthHeatingRate(2, false));
        assertEquals(0, ForgingDisciplineMath.hearthLightEmission(0));
        assertEquals(15, ForgingDisciplineMath.hearthLightEmission(3));
    }

    @Test
    void hammerAndTongsSignificantlyReduceColdWorkStressAndRetainHeat() {
        ForgingState warm = new ForgingState(Map.of("earth_core:iron", 988, "earth_core:carbon", 12),
                620, 0, 0, 0, false, "none", 0, false, 0, 10, 0);
        ForgingCraftEngine.StrikeOutcome raw = EarthCoreApi.forgingCraft()
                .strike(warm, StrikeZone.EDGE);
        ForgingState bare = raw.nextState();
        ForgingState equipped = ForgingDisciplineMath.refineStrikeWithTools(warm, raw, true, true);
        assertTrue(equipped.structuralStress() < bare.structuralStress(),
                "Hammer + Tongs should cut cold-work stress compared to bare hammering");
        assertTrue(equipped.temperatureK() > bare.temperatureK(),
                "Smithing Tongs should reduce conductive heat loss");
    }

    @Test
    void whetstonePolishesStressAndSharpensCoolQuenchedBlades() {
        ForgingState hot = new ForgingState(Map.of("earth_core:iron", 988, "earth_core:carbon", 12),
                980, 2, 2, 1, true, "water", 0, true, 1, 18, 1);
        assertFalse(ForgingDisciplineMath.honeWithWhetstone(hot).accepted());

        ForgingState cool = hot.withTemperature(300);
        ForgingDisciplineMath.HoneOutcome res = ForgingDisciplineMath.honeWithWhetstone(cool);
        assertTrue(res.accepted());
        assertEquals(12, res.stressRemoved());
        assertEquals(6, res.nextState().structuralStress());
        assertEquals(3, res.nextState().edgeStrikes());
    }

    @Test
    void crossDomainQuenchTroughMediaEvaluateToTranscendentGrades() {
        ForgingEnergyBridge.register();
        assertTrue(EarthCoreApi.itemSubstances().find(ForgingEnergyBridge.ALLOY_BILLET_ITEM_ID)
                .map(p -> p.forgeableBlank()).orElse(false));

        String[] crossMedia = {"spirit_spring", "liquid_aether", "holy_water", "resonant_flux"};
        String[] expectedGrades = {"spirit_forged", "aether_forged", "sanctified_forged", "resonant_forged"};

        for (int i = 0; i < crossMedia.length; i++) {
            SolutionComposition sol = ForgingDisciplineMath.solutionForTroughMedium(crossMedia[i]);
            assertEquals(crossMedia[i], ForgingDisciplineMath.inferTroughMedium(sol));

            ForgingState hotForged = new ForgingState(
                    Map.of("earth_core:iron", 988, "earth_core:carbon", 12),
                    1200, 2, 2, 1, false, "none", 0, false, 0, 0, 2
            );
            ForgingCraftEngine.QuenchOutcome q = EarthCoreApi.forgingCraft().quench(hotForged, sol, false);
            assertTrue(q.hardened());
            assertEquals(crossMedia[i], q.mediumId());
            ForgingState tempered = new ForgingState(
                    q.nextState().alloyPermille(), 300, 2, 2, 1,
                    true, q.mediumId(), q.nextState().quenchSpiritPpm(), true, 1, 0, 2
            );
            ForgingCraftEngine.BladeMetrics metrics = EarthCoreApi.forgingCraft()
                    .evaluate(tempered, EarthCoreApi.substances(), EarthCoreApi.matter());
            assertEquals(expectedGrades[i], metrics.gradeKey(), "Expected grade for medium " + crossMedia[i]);
        }
    }
}
