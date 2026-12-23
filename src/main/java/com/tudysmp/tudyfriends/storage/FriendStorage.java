package com.tudysmp.tudyfriends.storage;

import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class FriendStorage {

    private final JavaPlugin plugin;
    private final StorageProvider provider;
    private final Map<UUID, Set<UUID>> cache = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> acceptingRequests = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> joinQuitNotify = new ConcurrentHashMap<>();

    public FriendStorage(JavaPlugin plugin, StorageProvider provider) {
        this.plugin = plugin;
        this.provider = provider;
    }

    public StorageProvider provider() {
        return provider;
    }

    public void loadPlayerAsync(UUID uuid, Runnable onLoaded) {
        provider.loadPlayer(uuid).thenAccept(data -> {
            Set<UUID> set = ConcurrentHashMap.newKeySet();
            set.addAll(data.friends());
            cache.put(uuid, set);
            acceptingRequests.put(uuid, data.acceptingRequests());
            joinQuitNotify.put(uuid, data.joinQuitNotify());
            if (onLoaded != null) {
                onLoaded.run();
            }
        });
    }

    public void unloadPlayer(UUID uuid) {
        cache.remove(uuid);
        acceptingRequests.remove(uuid);
        joinQuitNotify.remove(uuid);
    }

    public Set<UUID> getFriends(UUID uuid) {
        Set<UUID> set = cache.get(uuid);
        return set != null ? Set.copyOf(set) : Set.of();
    }

    public int getFriendCount(UUID uuid) {
        Set<UUID> set = cache.get(uuid);
        return set != null ? set.size() : 0;
    }

    public boolean areFriends(UUID a, UUID b) {
        Set<UUID> set = cache.get(a);
        return set != null && set.contains(b);
    }

    public int getMaxFriends() {
        return Math.max(1, plugin.getConfig().getInt("limits.max-friends", 50));
    }

    public boolean isAcceptingRequests(UUID uuid) {
        return acceptingRequests.getOrDefault(uuid, true);
    }

    public boolean toggleAcceptingRequests(UUID uuid) {
        boolean next = !isAcceptingRequests(uuid);
        acceptingRequests.put(uuid, next);
        provider.setAcceptingRequests(uuid, next);
        return next;
    }

    public void setAcceptingRequests(UUID uuid, boolean enabled) {
        acceptingRequests.put(uuid, enabled);
        provider.setAcceptingRequests(uuid, enabled);
    }

    public boolean isJoinQuitNotifyEnabled(UUID uuid) {
        return joinQuitNotify.getOrDefault(uuid, true);
    }

    public boolean toggleJoinQuitNotify(UUID uuid) {
        boolean next = !isJoinQuitNotifyEnabled(uuid);
        joinQuitNotify.put(uuid, next);
        provider.setJoinQuitNotify(uuid, next);
        return next;
    }

    public void addMutualFriends(UUID a, UUID b) {
        cache.computeIfAbsent(a, k -> ConcurrentHashMap.newKeySet()).add(b);
        cache.computeIfAbsent(b, k -> ConcurrentHashMap.newKeySet()).add(a);
        provider.addMutualFriendship(a, b, System.currentTimeMillis());
    }

    public void removeMutualFriends(UUID a, UUID b) {
        Set<UUID> setA = cache.get(a);
        if (setA != null) {
            setA.remove(b);
        }
        Set<UUID> setB = cache.get(b);
        if (setB != null) {
            setB.remove(a);
        }
        provider.removeMutualFriendship(a, b);
    }
}
