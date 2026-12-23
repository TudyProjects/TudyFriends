package com.tudysmp.tudyfriends.storage;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class SqliteStorageProvider implements StorageProvider {

    private final SqliteDatabase database;

    public SqliteStorageProvider(SqliteDatabase database) {
        this.database = database;
    }

    @Override
    public CompletableFuture<Void> init() {
        return database.run(conn -> {
            try (Statement st = conn.createStatement()) {
                st.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS tudyfriends_friendships (
                            player_uuid TEXT NOT NULL,
                            friend_uuid TEXT NOT NULL,
                            created_at  INTEGER NOT NULL,
                            PRIMARY KEY (player_uuid, friend_uuid)
                        )""");
                st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_tudyfriends_player ON tudyfriends_friendships(player_uuid)");
                st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_tudyfriends_friend ON tudyfriends_friendships(friend_uuid)");

                st.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS tudyfriends_settings (
                            player_uuid        TEXT PRIMARY KEY,
                            accepting_requests INTEGER NOT NULL DEFAULT 1,
                            join_quit_notify   INTEGER NOT NULL DEFAULT 1
                        )""");
                try {
                    st.executeUpdate("ALTER TABLE tudyfriends_settings ADD COLUMN join_quit_notify INTEGER NOT NULL DEFAULT 1");
                } catch (SQLException ignored) {
                }

                st.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS tudyfriends_requests (
                            sender_uuid TEXT NOT NULL,
                            sender_name TEXT NOT NULL,
                            target_uuid TEXT NOT NULL,
                            expires_at  INTEGER NOT NULL,
                            PRIMARY KEY (sender_uuid, target_uuid)
                        )""");
                st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_tudyfriends_req_target ON tudyfriends_requests(target_uuid)");
            }
        });
    }

    @Override
    public CompletableFuture<PlayerFriendData> loadPlayer(UUID playerId) {
        return database.supply(conn -> {
            Set<UUID> friends = new HashSet<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT friend_uuid FROM tudyfriends_friendships WHERE player_uuid = ?")) {
                ps.setString(1, playerId.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        try {
                            friends.add(UUID.fromString(rs.getString("friend_uuid")));
                        } catch (IllegalArgumentException ignored) {
                        }
                    }
                }
            }

            boolean accepting = true;
            boolean joinQuitNotify = true;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT accepting_requests, join_quit_notify FROM tudyfriends_settings WHERE player_uuid = ?")) {
                ps.setString(1, playerId.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        accepting = rs.getInt("accepting_requests") != 0;
                        joinQuitNotify = rs.getInt("join_quit_notify") != 0;
                    }
                }
            }

            return new PlayerFriendData(friends, accepting, joinQuitNotify);
        });
    }

    @Override
    public CompletableFuture<Void> addMutualFriendship(UUID a, UUID b, long createdAt) {
        return database.transaction(conn -> {
            String sql = "INSERT OR IGNORE INTO tudyfriends_friendships (player_uuid, friend_uuid, created_at) VALUES (?, ?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, a.toString());
                ps.setString(2, b.toString());
                ps.setLong(3, createdAt);
                ps.addBatch();

                ps.setString(1, b.toString());
                ps.setString(2, a.toString());
                ps.setLong(3, createdAt);
                ps.addBatch();

                ps.executeBatch();
            }
        });
    }

    @Override
    public CompletableFuture<Void> removeMutualFriendship(UUID a, UUID b) {
        return database.transaction(conn -> {
            String sql = "DELETE FROM tudyfriends_friendships WHERE (player_uuid = ? AND friend_uuid = ?) OR (player_uuid = ? AND friend_uuid = ?)";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, a.toString());
                ps.setString(2, b.toString());
                ps.setString(3, b.toString());
                ps.setString(4, a.toString());
                ps.executeUpdate();
            }
        });
    }

    @Override
    public CompletableFuture<Void> setAcceptingRequests(UUID playerId, boolean accepting) {
        return database.run(conn -> {
            String sql = """
                    INSERT INTO tudyfriends_settings (player_uuid, accepting_requests)
                    VALUES (?, ?)
                    ON CONFLICT(player_uuid) DO UPDATE SET accepting_requests = excluded.accepting_requests""";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, playerId.toString());
                ps.setInt(2, accepting ? 1 : 0);
                ps.executeUpdate();
            }
        });
    }

    @Override
    public CompletableFuture<Void> setJoinQuitNotify(UUID playerId, boolean enabled) {
        return database.run(conn -> {
            String sql = """
                    INSERT INTO tudyfriends_settings (player_uuid, join_quit_notify)
                    VALUES (?, ?)
                    ON CONFLICT(player_uuid) DO UPDATE SET join_quit_notify = excluded.join_quit_notify""";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, playerId.toString());
                ps.setInt(2, enabled ? 1 : 0);
                ps.executeUpdate();
            }
        });
    }

    @Override
    public CompletableFuture<Void> upsertRequest(UUID senderId, String senderName, UUID targetId, long expiresAt) {
        return database.run(conn -> {
            String sql = """
                    INSERT INTO tudyfriends_requests (sender_uuid, sender_name, target_uuid, expires_at)
                    VALUES (?, ?, ?, ?)
                    ON CONFLICT(sender_uuid, target_uuid) DO UPDATE SET
                        sender_name = excluded.sender_name,
                        expires_at = excluded.expires_at""";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, senderId.toString());
                ps.setString(2, senderName);
                ps.setString(3, targetId.toString());
                ps.setLong(4, expiresAt);
                ps.executeUpdate();
            }
        });
    }

    @Override
    public CompletableFuture<Void> deleteRequest(UUID senderId, UUID targetId) {
        return database.run(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "DELETE FROM tudyfriends_requests WHERE sender_uuid = ? AND target_uuid = ?")) {
                ps.setString(1, senderId.toString());
                ps.setString(2, targetId.toString());
                ps.executeUpdate();
            }
        });
    }

    @Override
    public CompletableFuture<Void> deleteExpiredRequests(long nowMillis) {
        return database.run(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "DELETE FROM tudyfriends_requests WHERE expires_at <= ?")) {
                ps.setLong(1, nowMillis);
                ps.executeUpdate();
            }
        });
    }

    @Override
    public void shutdown() {
        database.close();
    }
}
