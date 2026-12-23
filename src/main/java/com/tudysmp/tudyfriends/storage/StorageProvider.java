package com.tudysmp.tudyfriends.storage;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface StorageProvider {

    record PlayerFriendData(Set<UUID> friends, boolean acceptingRequests, boolean joinQuitNotify) {}

    CompletableFuture<Void> init();

    CompletableFuture<PlayerFriendData> loadPlayer(UUID playerId);

    CompletableFuture<Void> addMutualFriendship(UUID a, UUID b, long createdAt);

    CompletableFuture<Void> removeMutualFriendship(UUID a, UUID b);

    CompletableFuture<Void> setAcceptingRequests(UUID playerId, boolean accepting);

    CompletableFuture<Void> setJoinQuitNotify(UUID playerId, boolean enabled);

    CompletableFuture<Void> upsertRequest(UUID senderId, String senderName, UUID targetId, long expiresAt);

    CompletableFuture<Void> deleteRequest(UUID senderId, UUID targetId);

    CompletableFuture<Void> deleteExpiredRequests(long nowMillis);

    void shutdown();
}
