package com.skyblockexp.ezrtp.config;

import com.skyblockexp.ezrtp.config.safety.SafetySettings;
import com.skyblockexp.ezrtp.teleport.heatmap.ClaimOverlaySettings;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SafetySettingsLeavesTest {

    @Test
    void leavesAreRejectedUnlessTurnedOff() {
        YamlConfiguration yaml = new YamlConfiguration();
        SafetySettings defaults = SafetySettings.fromConfiguration(yaml, null);
        assertTrue(defaults.isRejectedLeaves(Material.JUNGLE_LEAVES));
        assertFalse(defaults.isRejectedLeaves(Material.DIRT));

        yaml.set("reject-leaves", false);
        assertFalse(SafetySettings.fromConfiguration(yaml, null).isRejectedLeaves(Material.JUNGLE_LEAVES));
    }

    @Test
    void askingForTheClaimOverlayTurnsItOn() {
        assertTrue(ClaimOverlaySettings.defaults().asEnabled().enabled());
    }
}
