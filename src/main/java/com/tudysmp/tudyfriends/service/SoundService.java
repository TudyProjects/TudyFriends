package com.tudysmp.tudyfriends.service;

import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Locale;

public final class SoundService {

    private final JavaPlugin plugin;

    public SoundService(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void play(Player player, String key) {
        if (!plugin.getConfig().getBoolean("sounds.enabled", true)) {
            return;
        }
        String base = "sounds." + key;
        String soundName = plugin.getConfig().getString(base + ".sound", "");
        if (soundName == null || soundName.isBlank()) {
            return;
        }

        Sound sound = resolveSound(soundName);
        if (sound == null) {
            return;
        }

        float volume = (float) plugin.getConfig().getDouble(base + ".volume", 0.8);
        float pitch = (float) plugin.getConfig().getDouble(base + ".pitch", 1.0);
        player.playSound(player.getLocation(), sound, volume, pitch);
    }

    private Sound resolveSound(String raw) {
        String normalized = raw.trim().toLowerCase(Locale.ROOT).replace('_', '.');
        Sound sound = Registry.SOUNDS.get(NamespacedKey.minecraft(normalized));
        if (sound != null) {
            return sound;
        }
        return Registry.SOUNDS.get(NamespacedKey.minecraft(raw.trim().toLowerCase(Locale.ROOT)));
    }
}
