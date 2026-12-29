package com.tudysmp.tudyfriends.service;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;

public final class MessageService {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final JavaPlugin plugin;
    private YamlConfiguration messagesConfig;

    public MessageService(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        ensureLocaleFile("en");
        ensureLocaleFile("tr");

        String locale = plugin.getConfig().getString("locale", "en").trim().toLowerCase(Locale.ROOT);
        Path target = plugin.getDataPath().resolve("locale").resolve("messages_" + locale + ".yml");
        if (!Files.isRegularFile(target)) {
            target = plugin.getDataPath().resolve("locale").resolve("messages_en.yml");
        }
        this.messagesConfig = YamlConfiguration.loadConfiguration(target.toFile());
    }

    private void ensureLocaleFile(String code) {
        String resource = "locale/messages_" + code + ".yml";
        Path path = plugin.getDataPath().resolve("locale").resolve("messages_" + code + ".yml");
        if (!Files.isRegularFile(path)) {
            try {
                if (plugin.getResource(resource) != null) {
                    plugin.saveResource(resource, false);
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void send(CommandSender sender, String key, TagResolver... resolvers) {
        String base = "messages." + key;
        String typeRaw = messagesConfig.getString(base + ".type", "CHAT");
        String textRaw = messagesConfig.getString(base + ".text", "");
        if (textRaw == null || textRaw.isBlank()) {
            return;
        }

        Component mainText = MM.deserialize(textRaw, resolvers);
        String type = typeRaw != null ? typeRaw.trim().toUpperCase(Locale.ROOT) : "CHAT";

        if (!(sender instanceof Player player)) {
            sender.sendMessage(mainText);
            return;
        }

        switch (type) {
            case "ACTIONBAR" -> player.sendActionBar(mainText);
            case "TITLE" -> {
                String subtitleRaw = messagesConfig.getString(base + ".subtitle", "");
                Component subtitle = (subtitleRaw != null && !subtitleRaw.isBlank())
                        ? MM.deserialize(subtitleRaw, resolvers)
                        : Component.empty();
                long fadeInMs = messagesConfig.getLong(base + ".fade-in-ms", 200L);
                long stayMs = messagesConfig.getLong(base + ".stay-ms", 1800L);
                long fadeOutMs = messagesConfig.getLong(base + ".fade-out-ms", 300L);
                player.showTitle(Title.title(
                        mainText,
                        subtitle,
                        Title.Times.times(
                                Duration.ofMillis(fadeInMs),
                                Duration.ofMillis(stayMs),
                                Duration.ofMillis(fadeOutMs)
                        )
                ));
            }
            default -> player.sendMessage(mainText);
        }
    }

    public String getRawText(String key, String fallback) {
        String val = messagesConfig.getString("messages." + key + ".text");
        return (val != null && !val.isBlank()) ? val : fallback;
    }

    public Component parse(String raw, TagResolver... resolvers) {
        return MM.deserialize(raw != null ? raw : "", resolvers);
    }
}
