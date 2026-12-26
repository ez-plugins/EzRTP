package com.skyblockexp.ezrtp.teleport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

class CountdownMovementTest {

    @Test
    void anotherWorldCountsAsMoved() {
        Location start = new Location(mock(World.class), 0, 64, 0);
        Location elsewhere = new Location(mock(World.class), 0, 64, 0);

        assertEquals(Double.MAX_VALUE, CountdownManager.movedDistanceSquared(elsewhere, start));
    }
}
