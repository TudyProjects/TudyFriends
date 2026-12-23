package com.tudysmp.tudyfriends.service;

import com.tudysmp.tudyfriends.storage.FriendStorage;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public final class FriendRequestManager {

    public record FriendRequest(UUID senderUuid, String senderName, UUID targetUuid, ScheduledTask expiryTask) {}

    private final JavaPlugin plugin;
    private final FriendStorage friendStorage;
    private final MessageService messageService;
    private final SoundService soundService;

    // targetUuid -> (senderUuid -> FriendRequest)
    private final Map<UUID, Map<UUID, FriendRequest>> incoming = new ConcurrentHashMap<>();

    public FriendRequestManager(
            JavaPlugin plugin,
            FriendStorage friendStorage,
            MessageService messageService,
            SoundService soundService
    ) {
        this.plugin = plugin;
        this.friendStorage = friendStorage;
        this.messageService = messageService;
        this.soundService = soundService;
    }

    public List<FriendRequest> getIncomingRequests(UUID targetUuid) {
        Map<UUID, FriendRequest> map = incoming.get(targetUuid);
        if (map == null || map.isEmpty()) {
            return List.of();
        }
        return new ArrayList<>(map.values());
    }

    public int getIncomingCount(UUID targetUuid) {
        Map<UUID, FriendRequest> map = incoming.get(targetUuid);
        return map != null ? map.size() : 0;
    }

    public void sendRequest(Player sender, Player target) {
        if (sender.getUniqueId().equals(target.getUniqueId())) {
            messageService.send(sender, "cannot-add-self");
            soundService.play(sender, "error");
            return;
        }

        if (friendStorage.areFriends(sender.getUniqueId(), target.getUniqueId())) {
            messageService.send(sender, "already-friends", Placeholder.unparsed("target", target.getName()));
            soundService.play(sender, "error");
            return;
        }

        if (!friendStorage.isAcceptingRequests(target.getUniqueId())) {
            messageService.send(sender, "target-requests-disabled", Placeholder.unparsed("target", target.getName()));
            soundService.play(sender, "error");
            return;
        }

        int max = friendStorage.getMaxFriends();
        if (friendStorage.getFriendCount(sender.getUniqueId()) >= max) {
            messageService.send(sender, "friend-limit-reached", Placeholder.unparsed("max", String.valueOf(max)));
            soundService.play(sender, "error");
            return;
        }

        if (friendStorage.getFriendCount(target.getUniqueId()) >= max) {
            messageService.send(sender, "target-limit-reached", Placeholder.unparsed("target", target.getName()));
            soundService.play(sender, "error");
            return;
        }

        Map<UUID, FriendRequest> targetRequests = incoming.computeIfAbsent(target.getUniqueId(), k -> new ConcurrentHashMap<>());
        if (targetRequests.containsKey(sender.getUniqueId())) {
            messageService.send(sender, "request-already-sent", Placeholder.unparsed("target", target.getName()));
            soundService.play(sender, "error");
            return;
        }

        long timeoutSec = Math.max(10L, plugin.getConfig().getLong("requests.timeout-seconds", 60L));
        UUID senderId = sender.getUniqueId();
        UUID targetId = target.getUniqueId();
        String senderName = sender.getName();
        String targetName = target.getName();
        long expiresAt = System.currentTimeMillis() + (timeoutSec * 1000L);
        friendStorage.provider().upsertRequest(senderId, senderName, targetId, expiresAt);

        ScheduledTask expiryTask = plugin.getServer().getAsyncScheduler().runDelayed(plugin, task -> {
            Map<UUID, FriendRequest> map = incoming.get(targetId);
            if (map != null && map.remove(senderId) != null) {
                friendStorage.provider().deleteRequest(senderId, targetId);
                Player onlineSender = Bukkit.getPlayer(senderId);
                if (onlineSender != null) {
                    messageService.send(onlineSender, "request-expired-sender", Placeholder.unparsed("target", targetName));
                }
                Player onlineTarget = Bukkit.getPlayer(targetId);
                if (onlineTarget != null) {
                    messageService.send(onlineTarget, "request-expired-target", Placeholder.unparsed("sender", senderName));
                }
            }
        }, timeoutSec, TimeUnit.SECONDS);

        targetRequests.put(senderId, new FriendRequest(senderId, senderName, targetId, expiryTask));

        messageService.send(sender, "request-sent", Placeholder.unparsed("target", targetName));
        soundService.play(sender, "request-sent");

        messageService.send(target, "request-received", Placeholder.unparsed("sender", senderName));

        Component acceptBtn = messageService.parse(messageService.getRawText("request-buttons-accept", "<green>[Kabul Et]</green>"))
                .clickEvent(ClickEvent.runCommand("/friend accept " + senderName))
                .hoverEvent(HoverEvent.showText(Component.text("İsteği kabul etmek için tıkla", NamedTextColor.GREEN)));

        Component denyBtn = messageService.parse(messageService.getRawText("request-buttons-deny", "<red>[Reddet]</red>"))
                .clickEvent(ClickEvent.runCommand("/friend deny " + senderName))
                .hoverEvent(HoverEvent.showText(Component.text("İsteği reddetmek için tıkla", NamedTextColor.RED)));

        target.sendMessage(Component.text("  ").append(acceptBtn).append(Component.text("  ")).append(denyBtn));
        soundService.play(target, "request-received");
    }

    public boolean acceptRequest(Player target, String senderName) {
        FriendRequest req = removeRequestBySenderName(target.getUniqueId(), senderName);
        if (req == null) {
            messageService.send(target, "no-pending-request", Placeholder.unparsed("target", senderName));
            soundService.play(target, "error");
            return false;
        }

        int max = friendStorage.getMaxFriends();
        if (friendStorage.getFriendCount(target.getUniqueId()) >= max) {
            messageService.send(target, "friend-limit-reached", Placeholder.unparsed("max", String.valueOf(max)));
            soundService.play(target, "error");
            return false;
        }

        friendStorage.addMutualFriends(target.getUniqueId(), req.senderUuid());

        messageService.send(target, "friend-accepted-self", Placeholder.unparsed("target", req.senderName()));
        soundService.play(target, "friend-added");

        Player onlineSender = Bukkit.getPlayer(req.senderUuid());
        if (onlineSender != null) {
            messageService.send(onlineSender, "friend-accepted-other", Placeholder.unparsed("player", target.getName()));
            soundService.play(onlineSender, "friend-added");
        }
        return true;
    }

    public boolean denyRequest(Player target, String senderName) {
        FriendRequest req = removeRequestBySenderName(target.getUniqueId(), senderName);
        if (req == null) {
            messageService.send(target, "no-pending-request", Placeholder.unparsed("target", senderName));
            soundService.play(target, "error");
            return false;
        }

        messageService.send(target, "friend-denied-self", Placeholder.unparsed("target", req.senderName()));
        soundService.play(target, "gui-click");

        Player onlineSender = Bukkit.getPlayer(req.senderUuid());
        if (onlineSender != null) {
            messageService.send(onlineSender, "friend-denied-other", Placeholder.unparsed("player", target.getName()));
        }
        return true;
    }

    public void clearPlayer(UUID uuid) {
        Map<UUID, FriendRequest> removed = incoming.remove(uuid);
        if (removed != null) {
            for (FriendRequest req : removed.values()) {
                req.expiryTask().cancel();
            }
        }
    }

    private FriendRequest removeRequestBySenderName(UUID targetUuid, String senderName) {
        Map<UUID, FriendRequest> map = incoming.get(targetUuid);
        if (map == null || map.isEmpty()) {
            return null;
        }
        for (Map.Entry<UUID, FriendRequest> entry : map.entrySet()) {
            if (entry.getValue().senderName().equalsIgnoreCase(senderName)) {
                FriendRequest req = map.remove(entry.getKey());
                if (req != null) {
                    req.expiryTask().cancel();
                    friendStorage.provider().deleteRequest(req.senderUuid(), targetUuid);
                }
                return req;
            }
        }
        return null;
    }
}
