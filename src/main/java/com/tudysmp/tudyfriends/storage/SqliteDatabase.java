package com.tudysmp.tudyfriends.storage;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public final class SqliteDatabase {

    @FunctionalInterface
    public interface SqlFunction<T> {
        T apply(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    public interface SqlConsumer {
        void accept(Connection connection) throws SQLException;
    }

    private final JavaPlugin plugin;
    private final Path databaseFile;
    private final ExecutorService executor;
    private Connection connection;

    public SqliteDatabase(JavaPlugin plugin, Path databaseFile) {
        this.plugin = plugin;
        this.databaseFile = databaseFile;
        String threadName = plugin.getName() + "-SQLite";
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, threadName);
            thread.setDaemon(true);
            return thread;
        });
    }

    public <T> CompletableFuture<T> supply(SqlFunction<T> function) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return function.apply(connection());
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "SQLite işlemi başarısız oldu: " + ex.getMessage(), ex);
                throw new CompletionException(ex);
            }
        }, executor);
    }

    public CompletableFuture<Void> run(SqlConsumer consumer) {
        return supply(conn -> {
            consumer.accept(conn);
            return null;
        });
    }

    public CompletableFuture<Void> transaction(SqlConsumer consumer) {
        return supply(conn -> {
            boolean prev = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                consumer.accept(conn);
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(prev);
            }
            return null;
        });
    }

    private Connection connection() throws SQLException {
        if (connection != null && !connection.isClosed()) {
            return connection;
        }
        try {
            Path parent = databaseFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
        } catch (IOException ex) {
            throw new SQLException("Veritabanı klasörü oluşturulamadı: " + ex.getMessage(), ex);
        }
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException ex) {
            throw new SQLException("SQLite JDBC sürücüsü bulunamadı.", ex);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + databaseFile.toAbsolutePath());
        try (Statement st = connection.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL");
            st.execute("PRAGMA synchronous=NORMAL");
            st.execute("PRAGMA busy_timeout=5000");
        }
        return connection;
    }

    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("SQLite bağlantısı kapatılamadı: " + ex.getMessage());
        }
    }
}
