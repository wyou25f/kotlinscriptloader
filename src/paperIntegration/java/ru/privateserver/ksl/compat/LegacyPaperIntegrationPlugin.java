package ru.privateserver.ksl.compat;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Verifies the production plugin can enable before testing the oldest runtime line. */
public final class LegacyPaperIntegrationPlugin extends JavaPlugin {
    @Override
    public void onEnable() {
        Plugin ksl = Bukkit.getPluginManager().getPlugin("KotlinScriptLoader");
        String result = ksl != null && ksl.isEnabled()
                ? "PASS"
                : "FAIL: KotlinScriptLoader did not enable";

        File directory = getDataFolder();
        if (!directory.exists() && !directory.mkdirs()) {
            getLogger().severe("Could not create integration result directory");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        try {
            Files.write(
                    new File(directory, "result.txt").toPath(),
                    result.getBytes(StandardCharsets.UTF_8)
            );
        } catch (IOException failure) {
            getLogger().severe("Could not write integration result: " + failure.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        if (!"PASS".equals(result)) {
            getLogger().severe(result);
            getServer().getPluginManager().disablePlugin(this);
        } else {
            getLogger().info("KSL legacy runtime smoke test passed.");
        }
    }
}
