package com.tudysmp.tudyfriends;

import com.tudysmp.tudyfriends.command.FriendCommandHandler;
import com.tudysmp.tudyfriends.gui.FriendsGuiService;
import com.tudysmp.tudyfriends.listener.FriendsListener;
import com.tudysmp.tudyfriends.service.FriendRequestManager;
import com.tudysmp.tudyfriends.service.MessageService;
import com.tudysmp.tudyfriends.service.SoundService;
import com.tudysmp.tudyfriends.storage.FriendStorage;
import com.tudysmp.tudyfriends.storage.StorageFactory;
import com.tudysmp.tudyfriends.storage.StorageProvider;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.UUID;

public final class TudyFriendsPlugin extends JavaPlugin {

    private StorageProvider storageProvider;
    private FriendStorage friendStorage;
    private MessageService messageService;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getConfig().options().copyDefaults(true);
        saveConfig();

        this.messageService = new MessageService(this);
        SoundService soundService = new SoundService(this);

        this.storageProvider = StorageFactory.create(this, "data/tudyfriends.db");
        this.friendStorage = new FriendStorage(this, storageProvider);
        storageProvider.init().thenRun(() -> {
            storageProvider.deleteExpiredRequests(System.currentTimeMillis());
            for (Player online : Bukkit.getOnlinePlayers()) {
                friendStorage.loadPlayerAsync(online.getUniqueId(), null);
            }
        });

        FriendRequestManager requestManager = new FriendRequestManager(this, friendStorage, messageService, soundService);
        FriendsGuiService guiService = new FriendsGuiService(this, friendStorage, requestManager, messageService, soundService);

        getServer().getPluginManager().registerEvents(
                new FriendsListener(this, friendStorage, requestManager, guiService, messageService, soundService),
                this
        );

        FriendCommandHandler commandHandler = new FriendCommandHandler(
                this, friendStorage, requestManager, guiService, messageService, soundService
        );
        for (String cmdName : List.of("friend", "tudyfriends")) {
            PluginCommand cmd = getCommand(cmdName);
            if (cmd != null) {
                cmd.setExecutor(commandHandler);
                cmd.setTabCompleter(commandHandler);
            }
        }

                new com.tudysmp.tudyfriends.util.UpdateChecker(this).checkAsync();
getComponentLogger().info(Component.text("TudyFriends başarıyla yüklendi! (Depolama: SQLite)", NamedTextColor.GREEN));
    }

    @Override
    public void onDisable() {
        if (storageProvider != null) {
            storageProvider.shutdown();
        }
    }

    public void reloadPluginConfigs() {
        reloadConfig();
        if (messageService != null) {
            messageService.reload();
        }
    }

    public boolean isAcceptingRequests(UUID uuid) {
        return friendStorage == null || friendStorage.isAcceptingRequests(uuid);
    }

    public boolean toggleAcceptingRequests(UUID uuid) {
        return friendStorage != null && friendStorage.toggleAcceptingRequests(uuid);
    }

    public void setAcceptingRequests(UUID uuid, boolean enabled) {
        if (friendStorage != null) {
            friendStorage.setAcceptingRequests(uuid, enabled);
        }
    }

    public int getFriendCount(UUID uuid) {
        return friendStorage != null ? friendStorage.getFriendCount(uuid) : 0;
    }

    public boolean areFriends(UUID a, UUID b) {
        return friendStorage != null && friendStorage.areFriends(a, b);
    }

    public boolean isJoinQuitNotifyEnabled(UUID uuid) {
        return friendStorage == null || friendStorage.isJoinQuitNotifyEnabled(uuid);
    }

    public boolean toggleJoinQuitNotify(UUID uuid) {
        return friendStorage != null && friendStorage.toggleJoinQuitNotify(uuid);
    }
}
