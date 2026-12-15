package com.smartspawner;

import java.io.IOException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SmartSpawnerMod implements ModInitializer {
    public static final String MOD_ID = "smartspawner";
    public static final Logger LOGGER = LoggerFactory.getLogger("SmartSpawner");

    private static volatile SpawnerConfig config = SpawnerConfig.defaults();
    private static MinecraftServer server;
    private static SpawnerManager manager;

    public static SpawnerConfig config() {
        return config;
    }

    public static MinecraftServer server() {
        return server;
    }

    /** Null while the server is not running. */
    public static SpawnerManager manager() {
        return manager;
    }

    /** Re-reads config/smartspawner.json. On error the previous config stays active. */
    public static void reloadConfig() throws IOException {
        config = SpawnerConfig.loadOrCreate();
    }

    @Override
    public void onInitialize() {
        try {
            config = SpawnerConfig.loadOrCreate();
        } catch (IOException e) {
            LOGGER.error("Could not load config/smartspawner.json, using defaults", e);
            config = SpawnerConfig.defaults();
        }

        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            server = s;
            manager = new SpawnerManager(s);
            manager.load();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            if (manager != null) {
                manager.save();
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            manager = null;
            server = null;
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (manager != null) {
                manager.tick();
            }
        });
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> SpawnerCommands.register(dispatcher));
        SpawnerEvents.register();

        LOGGER.info("SmartSpawner initialised (server-side only)");
    }
}
