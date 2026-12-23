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
    private final Path messagesPath;
    private YamlConfiguration messagesConfig;

    public MessageService(JavaPlugin plugin) {
        this.plugin = plugin;
        this.messagesPath = plugin.getDataPath().resolve("messages.yml");
        reload();
    }

    public void reload() {
        if (!Files.isRegularFile(messagesPath)) {
            plugin.saveResource("messages.yml", false);
        }
        this.messagesConfig = YamlConfiguration.loadConfiguration(messagesPath.toFile());
    }

    public String getRawText(String key, String fallback) {
        String val = messagesConfig.getString("messages." + key + ".text", fallback);
        return val != null ? val : fallback;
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
                Title title = Title.title(
                        mainText,
                        subtitle,
                        Title.Times.times(
                                Duration.ofMillis(fadeInMs),
                                Duration.ofMillis(stayMs),
                                Duration.ofMillis(fadeOutMs)
                        )
                );
                player.showTitle(title);
            }
            default -> player.sendMessage(mainText);
        }
    }

    public Component parse(String raw, TagResolver... resolvers) {
        return MM.deserialize(raw != null ? raw : "", resolvers);
    }
}
