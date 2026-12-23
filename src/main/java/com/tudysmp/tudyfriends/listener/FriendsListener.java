package com.tudysmp.tudyfriends.listener;

import com.tudysmp.tudyfriends.gui.FriendsGuiService;
import com.tudysmp.tudyfriends.service.FriendRequestManager;
import com.tudysmp.tudyfriends.service.MessageService;
import com.tudysmp.tudyfriends.service.SoundService;
import com.tudysmp.tudyfriends.storage.FriendStorage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.UUID;

public final class FriendsListener implements Listener {

    private final JavaPlugin plugin;
    private final FriendStorage friendStorage;
    private final FriendRequestManager requestManager;
    private final FriendsGuiService guiService;
    private final MessageService messageService;
    private final SoundService soundService;

    public FriendsListener(
            JavaPlugin plugin,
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

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player joining = event.getPlayer();
        UUID uuid = joining.getUniqueId();
        String name = joining.getName();

        friendStorage.loadPlayerAsync(uuid, () -> {
            if (!plugin.getConfig().getBoolean("notifications.join-notify", true)) {
                return;
            }
            for (UUID friendId : friendStorage.getFriends(uuid)) {
                if (!friendStorage.isJoinQuitNotifyEnabled(friendId)) {
                    continue;
                }
                Player onlineFriend = Bukkit.getPlayer(friendId);
                if (onlineFriend != null && onlineFriend.isOnline()) {
                    onlineFriend.getScheduler().run(plugin, task -> {
                        messageService.send(onlineFriend, "friend-joined", Placeholder.unparsed("friend", name));
                        soundService.play(onlineFriend, "friend-join");
                    }, null);
                }
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player leaving = event.getPlayer();
        UUID uuid = leaving.getUniqueId();
        String name = leaving.getName();

        if (plugin.getConfig().getBoolean("notifications.quit-notify", true)) {
            for (UUID friendId : friendStorage.getFriends(uuid)) {
                if (!friendStorage.isJoinQuitNotifyEnabled(friendId)) {
                    continue;
                }
                Player onlineFriend = Bukkit.getPlayer(friendId);
                if (onlineFriend != null && onlineFriend.isOnline()) {
                    messageService.send(onlineFriend, "friend-quit", Placeholder.unparsed("friend", name));
                }
            }
        }

        requestManager.clearPlayer(uuid);
        friendStorage.unloadPlayer(uuid);
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (isOurGui(event.getInventory().getHolder())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!isOurGui(holder)) {
            return;
        }

        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getInventory())) {
            return;
        }

        int slot = event.getSlot();
        ClickType click = event.getClick();

        if (holder instanceof FriendsGuiService.FriendsMenuHolder friendsHolder) {
            handleFriendsClick(player, friendsHolder, slot, click);
        } else if (holder instanceof FriendsGuiService.RequestsMenuHolder requestsHolder) {
            handleRequestsClick(player, requestsHolder, slot, click);
        } else if (holder instanceof FriendsGuiService.StatsMenuHolder statsHolder) {
            if (slot == FriendsGuiService.SLOT_BACK_27) {
                soundService.play(player, "gui-click");
                guiService.openFriendsMenu(player, statsHolder.returnPage());
            }
        } else if (holder instanceof FriendsGuiService.ConfirmRemoveHolder confirmHolder) {
            handleConfirmRemoveClick(player, confirmHolder, slot);
        }
    }

    private void handleFriendsClick(
            Player player,
            FriendsGuiService.FriendsMenuHolder holder,
            int slot,
            ClickType click
    ) {
        if (slot == FriendsGuiService.SLOT_PREV && holder.page() > 0) {
            soundService.play(player, "gui-click");
            guiService.openFriendsMenu(player, holder.page() - 1);
            return;
        }

        if (slot == FriendsGuiService.SLOT_REQUESTS) {
            guiService.openRequestsMenu(player);
            return;
        }

        if (slot == FriendsGuiService.SLOT_NEXT) {
            int total = friendStorage.getFriendCount(player.getUniqueId());
            int totalPages = Math.max(1, (int) Math.ceil((double) total / FriendsGuiService.FRIENDS_PER_PAGE));
            if (holder.page() + 1 < totalPages) {
                soundService.play(player, "gui-click");
                guiService.openFriendsMenu(player, holder.page() + 1);
            }
            return;
        }

        UUID friendUuid = holder.slotFriends().get(slot);
        if (friendUuid == null) {
            return;
        }

        if (click.isRightClick()) {
            guiService.openConfirmRemoveMenu(player, friendUuid, holder.page());
        } else if (click.isLeftClick()) {
            guiService.openStatsMenu(player, friendUuid, holder.page());
        }
    }

    private void handleRequestsClick(
            Player player,
            FriendsGuiService.RequestsMenuHolder holder,
            int slot,
            ClickType click
    ) {
        if (slot == FriendsGuiService.SLOT_BACK_27) {
            soundService.play(player, "gui-click");
            guiService.openFriendsMenu(player, 0);
            return;
        }

        String senderName = holder.slotSenders().get(slot);
        if (senderName == null) {
            return;
        }

        if (click.isLeftClick()) {
            requestManager.acceptRequest(player, senderName);
            guiService.openRequestsMenu(player);
        } else if (click.isRightClick()) {
            requestManager.denyRequest(player, senderName);
            guiService.openRequestsMenu(player);
        }
    }

    private void handleConfirmRemoveClick(
            Player player,
            FriendsGuiService.ConfirmRemoveHolder holder,
            int slot
    ) {
        if (slot == FriendsGuiService.SLOT_CANCEL) {
            soundService.play(player, "gui-click");
            guiService.openFriendsMenu(player, holder.returnPage());
            return;
        }

        if (slot == FriendsGuiService.SLOT_CONFIRM) {
            friendStorage.removeMutualFriends(player.getUniqueId(), holder.friendUuid());
            messageService.send(player, "friend-removed-self", Placeholder.unparsed("target", holder.friendName()));
            soundService.play(player, "friend-removed");

            Player onlineTarget = Bukkit.getPlayer(holder.friendUuid());
            if (onlineTarget != null && onlineTarget.isOnline()) {
                messageService.send(onlineTarget, "friend-removed-other", Placeholder.unparsed("player", player.getName()));
            }
            guiService.openFriendsMenu(player, holder.returnPage());
        }
    }

    private boolean isOurGui(InventoryHolder holder) {
        return holder instanceof FriendsGuiService.FriendsMenuHolder
                || holder instanceof FriendsGuiService.RequestsMenuHolder
                || holder instanceof FriendsGuiService.StatsMenuHolder
                || holder instanceof FriendsGuiService.ConfirmRemoveHolder;
    }
}
