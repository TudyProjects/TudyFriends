package com.tudysmp.tudyfriends.command;

import com.tudysmp.tudyfriends.TudyFriendsPlugin;
import com.tudysmp.tudyfriends.gui.FriendsGuiService;
import com.tudysmp.tudyfriends.service.FriendRequestManager;
import com.tudysmp.tudyfriends.service.MessageService;
import com.tudysmp.tudyfriends.service.SoundService;
import com.tudysmp.tudyfriends.storage.FriendStorage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class FriendCommandHandler implements TabExecutor {

    private final TudyFriendsPlugin plugin;
    private final FriendStorage friendStorage;
    private final FriendRequestManager requestManager;
    private final FriendsGuiService guiService;
    private final MessageService messageService;
    private final SoundService soundService;

    public FriendCommandHandler(
            TudyFriendsPlugin plugin,
            FriendStorage friendStorage,
            FriendRequestManager requestManager,
            FriendsGuiService guiService,
            MessageService messageService,
            SoundService soundService
    ) {
        this.plugin = plugin;
        this.friendStorage = friendStorage;
        this.requestManager = requestManager;
        this.guiService = guiService;
        this.messageService = messageService;
        this.soundService = soundService;
    }

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if ("tudyfriends".equals(cmd)) {
            return handleAdmin(sender, args);
        }

        if (!(sender instanceof Player player)) {
            messageService.send(sender, "only-players");
            return true;
        }

        if (args.length == 0) {
            guiService.openFriendsMenu(player, 0);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "add", "ekle" -> {
                if (args.length < 2) {
                    messageService.send(player, "usage");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    target = Bukkit.getPlayer(args[1]);
                }
                if (target == null) {
                    messageService.send(player, "player-not-found", Placeholder.unparsed("target", args[1]));
                    soundService.play(player, "error");
                    return true;
                }
                requestManager.sendRequest(player, target);
            }
            case "accept", "kabul" -> {
                if (args.length < 2) {
                    messageService.send(player, "usage");
                    return true;
                }
                requestManager.acceptRequest(player, args[1]);
            }
            case "deny", "reddet" -> {
                if (args.length < 2) {
                    messageService.send(player, "usage");
                    return true;
                }
                requestManager.denyRequest(player, args[1]);
            }
            case "del", "remove", "sil" -> {
                if (args.length < 2) {
                    messageService.send(player, "usage");
                    return true;
                }
                handleRemoveFriend(player, args[1]);
            }
            case "requests", "istekler" -> guiService.openRequestsMenu(player);
            case "toggle", "istek" -> {
                boolean enabled = friendStorage.toggleAcceptingRequests(player.getUniqueId());
                messageService.send(player, enabled ? "requests-enabled" : "requests-disabled");
                soundService.play(player, "gui-click");
            }
            default -> messageService.send(player, "usage");
        }
        return true;
    }

    private void handleRemoveFriend(Player player, String targetName) {
        UUID foundId = null;
        String foundName = targetName;

        for (UUID friendId : friendStorage.getFriends(player.getUniqueId())) {
            OfflinePlayer offline = Bukkit.getOfflinePlayer(friendId);
            if (offline.getName() != null && offline.getName().equalsIgnoreCase(targetName)) {
                foundId = friendId;
                foundName = offline.getName();
                break;
            }
        }

        if (foundId == null) {
            messageService.send(player, "not-friends", Placeholder.unparsed("target", targetName));
            soundService.play(player, "error");
            return;
        }

        friendStorage.removeMutualFriends(player.getUniqueId(), foundId);
        messageService.send(player, "friend-removed-self", Placeholder.unparsed("target", foundName));
        soundService.play(player, "friend-removed");

        Player onlineTarget = Bukkit.getPlayer(foundId);
        if (onlineTarget != null && onlineTarget.isOnline()) {
            messageService.send(onlineTarget, "friend-removed-other", Placeholder.unparsed("player", player.getName()));
        }
    }

    private boolean handleAdmin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("tudyfriends.admin")) {
            messageService.send(sender, "no-permission");
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            plugin.reloadPluginConfigs();
            messageService.send(sender, "reloaded");
            return true;
        }
        sender.sendMessage(messageService.parse("<aqua>Kullanım: <white>/tudyfriends reload</white></aqua>"));
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if ("tudyfriends".equals(cmd)) {
            if (args.length == 1 && sender.hasPermission("tudyfriends.admin")) {
                return filterPrefix(List.of("reload"), args[0]);
            }
            return List.of();
        }

        if (!(sender instanceof Player player)) {
            return List.of();
        }

        if (args.length == 1) {
            boolean turkish = label.toLowerCase(Locale.ROOT).startsWith("arkadas");
            List<String> subs = turkish
                    ? List.of("ekle", "kabul", "reddet", "sil", "istekler", "istek")
                    : List.of("add", "accept", "deny", "del", "requests", "toggle");
            return filterPrefix(subs, args[0]);
        }

        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            return switch (sub) {
                case "add", "ekle" -> {
                    List<String> candidates = new ArrayList<>();
                    for (Player online : Bukkit.getOnlinePlayers()) {
                        if (!online.equals(player) && !friendStorage.areFriends(player.getUniqueId(), online.getUniqueId())) {
                            candidates.add(online.getName());
                        }
                    }
                    yield filterPrefix(candidates, args[1]);
                }
                case "accept", "kabul", "deny", "reddet" -> {
                    List<String> senders = requestManager.getIncomingRequests(player.getUniqueId()).stream()
                            .map(FriendRequestManager.FriendRequest::senderName)
                            .toList();
                    yield filterPrefix(senders, args[1]);
                }
                case "del", "remove", "sil" -> {
                    List<String> friendNames = new ArrayList<>();
                    for (UUID id : friendStorage.getFriends(player.getUniqueId())) {
                        OfflinePlayer offline = Bukkit.getOfflinePlayer(id);
                        if (offline.getName() != null) {
                            friendNames.add(offline.getName());
                        }
                    }
                    yield filterPrefix(friendNames, args[1]);
                }
                default -> List.of();
            };
        }

        return List.of();
    }

    private List<String> filterPrefix(List<String> candidates, String input) {
        String lower = input.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String c : candidates) {
            if (c.toLowerCase(Locale.ROOT).startsWith(lower)) {
                result.add(c);
            }
        }
        return result;
    }
}
