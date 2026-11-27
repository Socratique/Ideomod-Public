package com.ideomancer.ideomod.gametest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * Gives the game test server an empty flat world to run in.
 *
 * Forge's game test server is the dedicated server with the test runner in place of the game loop,
 * so its world comes from server.properties like any server's: ordinary terrain, with a new random
 * seed on every run. The tests are laid out at y=-60, and each one's plot is cut out of that terrain
 * (a floor of flat-world layers, air for twenty blocks above the template). So every test ran in a
 * pit at the bottom of the world: deepslate caves, lava lakes and water round it, and whatever the
 * seed put above it as a ceiling. Clearing a plot tells the blocks round it they have a new
 * neighbour, so gravel in the ceiling fell about forty ticks into the tests below. A block of it
 * landing in the one-block gap between the two Transmitters of the wireless circuit tests (the
 * receiver powers it, the source beside it reads that as a signal of its own, and never goes off)
 * failed those tests in one run in eight, whenever the seed had gravel right there.
 *
 * Nothing in the mod was at fault, and the runner offers no setting for the world. But mods are
 * constructed before the server reads server.properties (ServerModLoader.load() comes first in
 * Forge's Main), so this sets the world type there, in the run folder, only when started as the
 * game test server: flat, no structures, the void biome (nothing spawns), the standard flat layers
 * (the same ones the runner lays under each plot). Above y=-61 there is only air.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public final class GameTestWorld {

    private static final Logger LOGGER = LoggerFactory.getLogger(GameTestWorld.class);

    private static final String FLAT = "{\"biome\":\"minecraft:the_void\",\"lakes\":false,\"features\":false,\"layers\":["
            + "{\"block\":\"minecraft:bedrock\",\"height\":1},{\"block\":\"minecraft:dirt\",\"height\":2},"
            + "{\"block\":\"minecraft:grass_block\",\"height\":1}]}";

    private GameTestWorld() {}

    /** Call from the mod's constructor. Does nothing unless this is the game test server. */
    public static void prepare() {
        if (!Boolean.getBoolean("forge.gameTestServer")) return;
        Path file = Paths.get("server.properties");
        try {
            Properties properties = new Properties();
            if (Files.exists(file)) {
                try (InputStream in = Files.newInputStream(file)) { properties.load(in); }
            }
            // -Dideomod.gametest.naturalWorld=true: the world as it used to be (natural terrain, a new
            // seed every run), to see again what it did to the tests.
            boolean natural = Boolean.getBoolean("ideomod.gametest.naturalWorld");
            boolean changed = set(properties, "level-type", natural ? "minecraft:normal" : "minecraft:flat");
            changed |= set(properties, "generator-settings", natural ? "{}" : FLAT);
            changed |= set(properties, "generate-structures", natural ? "true" : "false");
            if (!changed) return;
            try (OutputStream out = Files.newOutputStream(file)) { properties.store(out, "Minecraft server properties"); }
            LOGGER.info("Game test server: world set to {} in {}", natural ? "natural terrain" : "an empty flat world", file.toAbsolutePath());
        } catch (Exception e) {
            LOGGER.warn("Game test server: could not set the world type in {}; the tests will run under natural terrain", file.toAbsolutePath(), e);
        }
    }

    private static boolean set(Properties properties, String key, String value) {
        if (value.equals(properties.getProperty(key))) return false;
        properties.setProperty(key, value);
        return true;
    }
}
