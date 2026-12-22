package com.xxsx.earth.forging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

final class ForgingV097QualityPassTest {
    private static final Pattern MC_FORMAT = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%]|$)");

    private static Path moduleRoot() {
        Path p = Path.of("").toAbsolutePath();
        return Files.exists(p.resolve("src/main/java")) ? p : p.resolve("neoforge-26.1.2");
    }

    @Test
    void worldRuntimeUsesExactEarthCoreForgeTranslationKeysAndArities() throws IOException {
        String runtime = Files.readString(
                moduleRoot().resolve("src/main/java/com/xxsx/earth/forging/ForgingWorldRuntime.java"),
                StandardCharsets.UTF_8);
        assertTrue(runtime.contains("\"msg.earth_core.forge.annealed\""),
                "Quench reset must use msg.earth_core.forge.annealed");
        assertTrue(runtime.contains("\"msg.earth_core.forge.temp_forge_ready\""),
                "msg.earth_core.forge.heated must pass second temperature-band argument");
        assertTrue(runtime.contains("\"msg.earth_core.forge.quenched_medium\""),
                "Non-spirit quench must use msg.earth_core.forge.quenched_medium (2 args)");
        assertFalse(runtime.contains("\"msg.earth_core.forge.quenched\""),
                "Legacy 0-arg msg.earth_core.forge.quenched must not be called with 2 args");
    }

    @Test
    void bothHearthAndAnvilScreensExposeStandard16x16GuideButton() throws IOException {
        String hearth = Files.readString(
                moduleRoot().resolve("src/main/java/com/xxsx/earth/forging/client/ForgeHearthScreen.java"),
                StandardCharsets.UTF_8);
        String anvil = Files.readString(
                moduleRoot().resolve("src/main/java/com/xxsx/earth/forging/client/SmithingAnvilScreen.java"),
                StandardCharsets.UTF_8);
        assertTrue(hearth.contains(".bounds(this.leftPos + 154, this.topPos + 2, 16, 16)"),
                "ForgeHearthScreen [?] guide button must be 16x16");
        assertTrue(anvil.contains(".bounds(this.leftPos + 154, this.topPos + 2, 16, 16)")
                && anvil.contains("renderAnvilGuidePanel"),
                "SmithingAnvilScreen must include 16x16 [?] guide button and inline guide panel");
    }

    @Test
    void langFilesHaveValidMinecraftFormatSpecifiersAndNoBareTrailingPercent() throws IOException {
        JsonObject en = JsonParser.parseString(Files.readString(
                moduleRoot().resolve("src/main/resources/assets/earth_forging/lang/en_us.json"),
                StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject zh = JsonParser.parseString(Files.readString(
                moduleRoot().resolve("src/main/resources/assets/earth_forging/lang/zh_cn.json"),
                StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(en.keySet(), zh.keySet());
        for (Map.Entry<String, JsonElement> e : en.entrySet()) {
            String k = e.getKey();
            assertEquals(validateMcFormat(k, "en_us", e.getValue().getAsString()),
                    validateMcFormat(k, "zh_cn", zh.get(k).getAsString()),
                    "Placeholder count mismatch for " + k);
        }
    }

    private static int validateMcFormat(String key, String lang, String val) {
        Matcher m = MC_FORMAT.matcher(val);
        int idx = 0, max = 0;
        while (m.find()) {
            String pos = m.group(1);
            String spec = m.group(2);
            if ("%".equals(spec)) continue;
            assertEquals("s", spec, "Invalid MC specifier '" + m.group(0) + "' in " + lang + " " + key);
            if (pos != null) max = Math.max(max, Integer.parseInt(pos));
            else max = Math.max(max, ++idx);
        }
        return max;
    }
}
