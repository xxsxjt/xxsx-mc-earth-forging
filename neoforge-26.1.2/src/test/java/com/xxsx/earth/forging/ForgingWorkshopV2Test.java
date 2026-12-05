package com.xxsx.earth.forging;

import com.xxsx.earth.core.api.v1.EarthCoreApi;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ForgingWorkshopV2Test {

    @Test
    void alloyCatalogAndCraftGradingWork() {
        assertEquals(6, ForgingAlloyCatalog.all().size());
        assertTrue(ForgingAlloyCatalog.find("damascus_steel").isPresent());
        assertTrue(ForgingAlloyCatalog.find("spirit_xuan_iron").isPresent());

        assertEquals(ForgingAlloyCatalog.CraftGrade.LEGENDARY,
                ForgingAlloyCatalog.evaluateGrade(12, true, 10, true, true));
        assertEquals(ForgingAlloyCatalog.CraftGrade.CRUDE,
                ForgingAlloyCatalog.evaluateGrade(0, false, 80, false, false));
    }

    @Test
    void v2RegistersHeatSourceAndBlacksmithGuild() {
        ForgingEnergyBridge.register();
        assertTrue(EarthCoreApi.engineering().findHeatSource("earth_forging:forge_hearth").isPresent());
        assertTrue(EarthCoreApi.sociology().findGuild("earth_forging:blacksmiths_guild").isPresent());
    }
}
