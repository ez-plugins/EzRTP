package com.skyblockexp.ezrtp.teleport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skyblockexp.ezrtp.config.effects.TrailAnimationSettings;
import com.skyblockexp.ezrtp.platform.PlatformScheduler;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TrailAnimatorTest {

    private final Deque<Runnable> scheduled = new ArrayDeque<>();
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private TrailAnimator animator;

    @BeforeEach
    void setUp() {
        PlatformScheduler scheduler = mock(PlatformScheduler.class);
        doAnswer(
                        invocation -> {
                            scheduled.add(invocation.getArgument(3));
                            return null;
                        })
                .when(scheduler)
                .executeRegionDelayed(any(), anyInt(), anyInt(), any(), anyLong());
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.isOnline()).thenReturn(true);
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        animator = new TrailAnimator(scheduler);
    }

    private static TrailAnimationSettings enabled() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("loading.enabled", true);
        yaml.set("landing.enabled", true);
        yaml.set("landing.duration-ticks", 6);
        return TrailAnimationSettings.fromConfiguration(yaml, null, null);
    }

    @Test
    void trailsStayOffWithoutTheConfigSection() {
        TrailAnimationSettings settings = TrailAnimationSettings.fromConfiguration(null, null, null);
        assertFalse(settings.getLoading().enabled());
        assertFalse(settings.getLanding().enabled());

        animator.startLoading(player, settings);
        animator.playLanding(player, new Location(world, 0, 64, 0), settings);
        assertTrue(scheduled.isEmpty());
    }

    @Test
    void loadingRepeatsUntilStopped() {
        animator.startLoading(player, enabled());
        scheduled.removeFirst().run();
        assertEquals(1, scheduled.size());

        animator.stopLoading(player.getUniqueId());
        scheduled.removeFirst().run();
        assertTrue(scheduled.isEmpty());
    }

    @Test
    void restartingDoesNotStackTrails() {
        animator.startLoading(player, enabled());
        animator.startLoading(player, enabled());
        scheduled.removeFirst().run();
        scheduled.removeFirst().run();
        assertEquals(1, scheduled.size());
    }

    @Test
    void landingEndsAfterItsDuration() {
        animator.playLanding(player, new Location(world, 0, 64, 0), enabled());
        int frames = 0;
        while (!scheduled.isEmpty()) {
            scheduled.removeFirst().run();
            frames++;
        }
        assertEquals(3, frames);
    }

    @Test
    void aLoadingFrameSendsTwoParticlesPerStrand() {
        animator.startLoading(player, enabled());

        verify(world, times(6))
                .spawnParticle(
                        any(Particle.class),
                        anyDouble(),
                        anyDouble(),
                        anyDouble(),
                        eq(1),
                        eq(0.0),
                        eq(0.0),
                        eq(0.0),
                        eq(0.0));
    }

    @Test
    void onlySoManyPlayersGetALoadingTrail() {
        for (int i = 0; i <= TrailAnimator.MAX_LOADING_TRAILS; i++) {
            when(player.getUniqueId()).thenReturn(UUID.randomUUID());
            animator.startLoading(player, enabled());
        }

        assertEquals(TrailAnimator.MAX_LOADING_TRAILS, scheduled.size());
    }
}
