package com.tudysmp.tudyfriends.gui;

import com.tudysmp.tudyfriends.service.FriendRequestManager;
import com.tudysmp.tudyfriends.service.MessageService;
import com.tudysmp.tudyfriends.service.SoundService;
import com.tudysmp.tudyfriends.storage.FriendStorage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.text.DecimalFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class FriendsGuiService {

    public static final int FRIENDS_PER_PAGE = 45;
    public static final int SLOT_PREV = 45;
    public static final int SLOT_REQUESTS = 49;
    public static final int SLOT_NEXT = 53;

    public static final int SLOT_BACK_27 = 22;
    public static final int SLOT_CANCEL = 11;
    public static final int SLOT_PREVIEW = 13;
    public static final int SLOT_CONFIRM = 15;

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DecimalFormat INT_FORMAT = new DecimalFormat("#,###");

    private static final List<Material> BLOCK_MATERIALS;

    static {
        List<Material> blocks = new ArrayList<>();
        for (Material m : Material.values()) {
            if (m.isBlock() && !m.isAir()) {
                blocks.add(m);
            }
        }
        BLOCK_MATERIALS = List.copyOf(blocks);
    }

    public static final class FriendsMenuHolder implements InventoryHolder {
        private final int page;
        private final Map<Integer, UUID> slotFriends = new HashMap<>();
        private Inventory inventory;

        public FriendsMenuHolder(int page) {
            this.page = page;
        }

        public int page() {
            return page;
        }

        public Map<Integer, UUID> slotFriends() {
            return slotFriends;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    public static final class RequestsMenuHolder implements InventoryHolder {
        private final Map<Integer, String> slotSenders = new HashMap<>();
        private Inventory inventory;

        public Map<Integer, String> slotSenders() {
            return slotSenders;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    public static final class StatsMenuHolder implements InventoryHolder {
        private final int returnPage;
        private Inventory inventory;

        public StatsMenuHolder(int returnPage) {
            this.returnPage = returnPage;
        }

        public int returnPage() {
            return returnPage;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    public static final class ConfirmRemoveHolder implements InventoryHolder {
        private final UUID friendUuid;
        private final String friendName;
        private final int returnPage;
        private Inventory inventory;

        public ConfirmRemoveHolder(UUID friendUuid, String friendName, int returnPage) {
            this.friendUuid = friendUuid;
            this.friendName = friendName;
            this.returnPage = returnPage;
        }

        public UUID friendUuid() {
            return friendUuid;
        }

        public String friendName() {
            return friendName;
        }

        public int returnPage() {
            return returnPage;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    private final JavaPlugin plugin;
    private final FriendStorage friendStorage;
    private final FriendRequestManager requestManager;
    private final MessageService messageService;
    private final SoundService soundService;

    public FriendsGuiService(
            JavaPlugin plugin,
            FriendStorage friendStorage,
            FriendRequestManager requestManager,
            MessageService messageService,
            SoundService soundService
    ) {
        this.plugin = plugin;
        this.friendStorage = friendStorage;
        this.requestManager = requestManager;
        this.messageService = messageService;
        this.soundService = soundService;
    }

    public void openFriendsMenu(Player player, int requestedPage) {
        FileConfiguration cfg = plugin.getConfig();
        List<OfflinePlayer> friends = new ArrayList<>();
        for (UUID friendId : friendStorage.getFriends(player.getUniqueId())) {
            friends.add(Bukkit.getOfflinePlayer(friendId));
        }

        friends.sort(Comparator
                .comparing((OfflinePlayer p) -> !p.isOnline())
                .thenComparing(p -> safeName(p), String.CASE_INSENSITIVE_ORDER));

        int totalPages = Math.max(1, (int) Math.ceil((double) friends.size() / FRIENDS_PER_PAGE));
        int page = Math.max(0, Math.min(requestedPage, totalPages - 1));

        String titleRaw = cfg.getString("gui.friends.title", "<dark_gray>ARKADAŞLAR (<aqua><current></aqua><dark_gray>/</dark_gray><aqua><max></aqua>)");
        Component title = messageService.parse(
                titleRaw,
                Placeholder.unparsed("current", String.valueOf(friends.size())),
                Placeholder.unparsed("max", String.valueOf(friendStorage.getMaxFriends()))
        );

        FriendsMenuHolder holder = new FriendsMenuHolder(page);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        if (friends.isEmpty()) {
            Material emptyMat = resolveMaterial(cfg.getString("gui.friends.empty-material", "BARRIER"), Material.BARRIER);
            String emptyName = cfg.getString("gui.friends.empty-name", "<red>Henüz Arkadaşın Yok</red>");
            List<String> emptyLore = cfg.getStringList("gui.friends.empty-lore");
            inv.setItem(0, createItem(emptyMat, emptyName, emptyLore));
        } else {
            int start = page * FRIENDS_PER_PAGE;
            int end = Math.min(friends.size(), start + FRIENDS_PER_PAGE);
            for (int i = start; i < end; i++) {
                int slot = i - start;
                OfflinePlayer friend = friends.get(i);
                inv.setItem(slot, buildFriendHead(friend));
                holder.slotFriends().put(slot, friend.getUniqueId());
            }
        }

        ItemStack filler = createFiller(cfg.getString("gui.friends.filler-material", "GRAY_STAINED_GLASS_PANE"));
        for (int slot = 45; slot < 54; slot++) {
            inv.setItem(slot, filler);
        }

        if (page > 0) {
            Material prevMat = resolveMaterial(cfg.getString("gui.friends.prev-page-material", "ARROW"), Material.ARROW);
            String prevName = cfg.getString("gui.friends.prev-page-name", "<aqua>← Önceki Sayfa</aqua>");
            inv.setItem(SLOT_PREV, createItem(prevMat, prevName, List.of()));
        }

        int incomingCount = requestManager.getIncomingCount(player.getUniqueId());
        Material bellMat = resolveMaterial(cfg.getString("gui.friends.requests-material", "BELL"), Material.BELL);
        String bellName = cfg.getString("gui.friends.requests-name", "<aqua>Gelen İstekler</aqua> <gray>(<aqua><count></aqua>)</gray>");
        List<String> bellLore = cfg.getStringList("gui.friends.requests-lore");
        inv.setItem(SLOT_REQUESTS, createItem(bellMat, bellName, bellLore, Placeholder.unparsed("count", String.valueOf(incomingCount))));

        if (page + 1 < totalPages) {
            Material nextMat = resolveMaterial(cfg.getString("gui.friends.next-page-material", "ARROW"), Material.ARROW);
            String nextName = cfg.getString("gui.friends.next-page-name", "<aqua>Sonraki Sayfa →</aqua>");
            inv.setItem(SLOT_NEXT, createItem(nextMat, nextName, List.of()));
        }

        player.openInventory(inv);
        soundService.play(player, "gui-open");
    }

    public void openRequestsMenu(Player player) {
        FileConfiguration cfg = plugin.getConfig();
        List<FriendRequestManager.FriendRequest> requests = requestManager.getIncomingRequests(player.getUniqueId());

        String titleRaw = cfg.getString("gui.requests.title", "<dark_gray>GELEN İSTEKLER (<aqua><count></aqua>)");
        Component title = messageService.parse(titleRaw, Placeholder.unparsed("count", String.valueOf(requests.size())));

        RequestsMenuHolder holder = new RequestsMenuHolder();
        Inventory inv = Bukkit.createInventory(holder, 27, title);
        holder.setInventory(inv);

        ItemStack filler = createFiller(cfg.getString("gui.requests.filler-material", "GRAY_STAINED_GLASS_PANE"));
        for (int slot = 18; slot < 27; slot++) {
            inv.setItem(slot, filler);
        }

        if (requests.isEmpty()) {
            Material emptyMat = resolveMaterial(cfg.getString("gui.requests.empty-material", "BARRIER"), Material.BARRIER);
            String emptyName = cfg.getString("gui.requests.empty-name", "<gray>Bekleyen istek yok</gray>");
            List<String> emptyLore = cfg.getStringList("gui.requests.empty-lore");
            inv.setItem(0, createItem(emptyMat, emptyName, emptyLore));
        } else {
            int maxSlots = Math.min(18, requests.size());
            String nameTemplate = cfg.getString("gui.requests.request-name", "<aqua><sender></aqua>");
            List<String> loreTemplate = cfg.getStringList("gui.requests.request-lore");
            for (int i = 0; i < maxSlots; i++) {
                FriendRequestManager.FriendRequest req = requests.get(i);
                OfflinePlayer senderOffline = Bukkit.getOfflinePlayer(req.senderUuid());
                inv.setItem(i, createSkull(senderOffline, nameTemplate, loreTemplate, Placeholder.unparsed("sender", req.senderName())));
                holder.slotSenders().put(i, req.senderName());
            }
        }

        Material backMat = resolveMaterial(cfg.getString("gui.requests.back-material", "ARROW"), Material.ARROW);
        String backName = cfg.getString("gui.requests.back-name", "<aqua>← Geri Dön</aqua>");
        inv.setItem(SLOT_BACK_27, createItem(backMat, backName, List.of()));

        player.openInventory(inv);
        soundService.play(player, "gui-click");
    }

    public void openStatsMenu(Player player, UUID friendUuid, int returnPage) {
        OfflinePlayer friend = Bukkit.getOfflinePlayer(friendUuid);
        String friendName = safeName(friend);

        // Compute stats asynchronously to prevent main-thread lag
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            int playTicks = friend.getStatistic(Statistic.PLAY_ONE_MINUTE);
            int playerKills = friend.getStatistic(Statistic.PLAYER_KILLS);
            int mobKills = friend.getStatistic(Statistic.MOB_KILLS);
            int deaths = friend.getStatistic(Statistic.DEATHS);

            long blocksMined = 0L;
            for (Material mat : BLOCK_MATERIALS) {
                try {
                    blocksMined += friend.getStatistic(Statistic.MINE_BLOCK, mat);
                } catch (IllegalArgumentException ignored) {
                }
            }

            String playtimeStr = formatPlaytime(playTicks);
            String firstPlayedStr = friend.getFirstPlayed() > 0
                    ? formatDate(friend.getFirstPlayed())
                    : "Bilinmiyor";
            String lastSeenStr = friend.isOnline()
                    ? "Şu an çevrimiçi"
                    : (friend.getLastSeen() > 0 ? formatDateTime(friend.getLastSeen()) : "Bilinmiyor");
            String blocksStr = INT_FORMAT.format(blocksMined);

            player.getScheduler().run(plugin, t -> {
                if (!player.isOnline()) {
                    return;
                }
                FileConfiguration cfg = plugin.getConfig();
                String titleRaw = cfg.getString("gui.stats.title", "<dark_gray>İSTATİSTİKLER · <aqua><friend></aqua>");
                Component title = messageService.parse(titleRaw, Placeholder.unparsed("friend", friendName));

                StatsMenuHolder holder = new StatsMenuHolder(returnPage);
                Inventory inv = Bukkit.createInventory(holder, 27, title);
                holder.setInventory(inv);

                ItemStack filler = createFiller(cfg.getString("gui.stats.filler-material", "GRAY_STAINED_GLASS_PANE"));
                for (int slot = 0; slot < 27; slot++) {
                    inv.setItem(slot, filler);
                }

                inv.setItem(11, createItem(
                        resolveMaterial(cfg.getString("gui.stats.playtime-material", "CLOCK"), Material.CLOCK),
                        cfg.getString("gui.stats.playtime-name", "<aqua>Toplam Oynama Süresi</aqua>"),
                        cfg.getStringList("gui.stats.playtime-lore"),
                        Placeholder.unparsed("playtime", playtimeStr)
                ));

                inv.setItem(12, createItem(
                        resolveMaterial(cfg.getString("gui.stats.kills-material", "IRON_SWORD"), Material.IRON_SWORD),
                        cfg.getString("gui.stats.kills-name", "<red>Öldürme İstatistikleri</red>"),
                        cfg.getStringList("gui.stats.kills-lore"),
                        Placeholder.unparsed("player_kills", String.valueOf(playerKills)),
                        Placeholder.unparsed("mob_kills", String.valueOf(mobKills))
                ));

                inv.setItem(13, createItem(
                        resolveMaterial(cfg.getString("gui.stats.deaths-material", "SKELETON_SKULL"), Material.SKELETON_SKULL),
                        cfg.getString("gui.stats.deaths-name", "<aqua>Ölüm Sayısı</aqua>"),
                        cfg.getStringList("gui.stats.deaths-lore"),
                        Placeholder.unparsed("deaths", String.valueOf(deaths))
                ));

                inv.setItem(14, createItem(
                        resolveMaterial(cfg.getString("gui.stats.blocks-material", "DIAMOND_PICKAXE"), Material.DIAMOND_PICKAXE),
                        cfg.getString("gui.stats.blocks-name", "<aqua>Kırılan Bloklar</aqua>"),
                        cfg.getStringList("gui.stats.blocks-lore"),
                        Placeholder.unparsed("blocks_mined", blocksStr)
                ));

                inv.setItem(15, createItem(
                        resolveMaterial(cfg.getString("gui.stats.activity-material", "COMPASS"), Material.COMPASS),
                        cfg.getString("gui.stats.activity-name", "<green>Sunucu Aktivitesi</green>"),
                        cfg.getStringList("gui.stats.activity-lore"),
                        Placeholder.unparsed("first_played", firstPlayedStr),
                        Placeholder.unparsed("last_seen", lastSeenStr)
                ));

                Material backMat = resolveMaterial(cfg.getString("gui.stats.back-material", "ARROW"), Material.ARROW);
                String backName = cfg.getString("gui.stats.back-name", "<aqua>← Geri Dön</aqua>");
                inv.setItem(SLOT_BACK_27, createItem(backMat, backName, List.of()));

                player.openInventory(inv);
                soundService.play(player, "gui-click");
            }, null);
        });
    }

    public void openConfirmRemoveMenu(Player player, UUID friendUuid, int returnPage) {
        FileConfiguration cfg = plugin.getConfig();
        OfflinePlayer friend = Bukkit.getOfflinePlayer(friendUuid);
        String friendName = safeName(friend);

        String titleRaw = cfg.getString("gui.confirm-remove.title", "<gray>ARKADAŞ SİLİNSİN Mİ? · <white><friend></white>");
        Component title = messageService.parse(titleRaw, Placeholder.unparsed("friend", friendName));

        ConfirmRemoveHolder holder = new ConfirmRemoveHolder(friendUuid, friendName, returnPage);
        Inventory inv = Bukkit.createInventory(holder, 27, title);
        holder.setInventory(inv);

        ItemStack filler = createFiller(cfg.getString("gui.confirm-remove.filler-material", "GRAY_STAINED_GLASS_PANE"));
        for (int slot = 0; slot < 27; slot++) {
            inv.setItem(slot, filler);
        }

        Material cancelMat = resolveMaterial(cfg.getString("gui.confirm-remove.cancel-material", "RED_CONCRETE"), Material.RED_CONCRETE);
        inv.setItem(SLOT_CANCEL, createItem(
                cancelMat,
                cfg.getString("gui.confirm-remove.cancel-name", "<red>İPTAL</red>"),
                cfg.getStringList("gui.confirm-remove.cancel-lore"),
                Placeholder.unparsed("friend", friendName)
        ));

        inv.setItem(SLOT_PREVIEW, buildFriendHead(friend));

        Material confirmMat = resolveMaterial(cfg.getString("gui.confirm-remove.confirm-material", "LIME_CONCRETE"), Material.LIME_CONCRETE);
        inv.setItem(SLOT_CONFIRM, createItem(
                confirmMat,
                cfg.getString("gui.confirm-remove.confirm-name", "<green>ONAYLA</green>"),
                cfg.getStringList("gui.confirm-remove.confirm-lore"),
                Placeholder.unparsed("friend", friendName)
        ));

        player.openInventory(inv);
        soundService.play(player, "gui-click");
    }

    private ItemStack buildFriendHead(OfflinePlayer friend) {
        FileConfiguration cfg = plugin.getConfig();
        String name = safeName(friend);
        Player online = friend.getPlayer();

        if (online != null && online.isOnline()) {
            String rawWorld = online.getWorld().getName();
            String worldDisplay = cfg.getString("worlds." + rawWorld, rawWorld);
            return createSkull(
                    friend,
                    cfg.getString("gui.friends.head-name-online", "<green>● <white><friend></white>"),
                    cfg.getStringList("gui.friends.head-lore-online"),
                    Placeholder.unparsed("friend", name),
                    Placeholder.unparsed("world", worldDisplay)
            );
        }

        String lastSeen = friend.getLastSeen() > 0 ? formatDateTime(friend.getLastSeen()) : "Bilinmiyor";
        return createSkull(
                friend,
                cfg.getString("gui.friends.head-name-offline", "<red>● <gray><friend></gray>"),
                cfg.getStringList("gui.friends.head-lore-offline"),
                Placeholder.unparsed("friend", name),
                Placeholder.unparsed("last_seen", lastSeen)
        );
    }

    private ItemStack createSkull(OfflinePlayer owner, String nameRaw, List<String> loreRaw, TagResolver... resolvers) {
        ItemStack stack = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) stack.getItemMeta();
        if (meta != null) {
            meta.setOwningPlayer(owner);
            meta.displayName(messageService.parse(nameRaw, resolvers).decoration(TextDecoration.ITALIC, false));
            if (loreRaw != null && !loreRaw.isEmpty()) {
                List<Component> lore = new ArrayList<>(loreRaw.size());
                for (String line : loreRaw) {
                    lore.add(messageService.parse(line, resolvers).decoration(TextDecoration.ITALIC, false));
                }
                meta.lore(lore);
            }
            meta.addItemFlags(ItemFlag.values());
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private ItemStack createFiller(String materialName) {
        ItemStack stack = new ItemStack(resolveMaterial(materialName, Material.GRAY_STAINED_GLASS_PANE));
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.empty());
            meta.addItemFlags(ItemFlag.values());
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private ItemStack createItem(Material material, String nameRaw, List<String> loreRaw, TagResolver... resolvers) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(messageService.parse(nameRaw, resolvers).decoration(TextDecoration.ITALIC, false));
            if (loreRaw != null && !loreRaw.isEmpty()) {
                List<Component> lore = new ArrayList<>(loreRaw.size());
                for (String line : loreRaw) {
                    lore.add(messageService.parse(line, resolvers).decoration(TextDecoration.ITALIC, false));
                }
                meta.lore(lore);
            }
            meta.addItemFlags(ItemFlag.values());
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private Material resolveMaterial(String name, Material fallback) {
        if (name == null || name.isBlank()) {
            return fallback;
        }
        Material mat = Material.matchMaterial(name.trim());
        return mat != null ? mat : fallback;
    }

    private String safeName(OfflinePlayer player) {
        return player.getName() != null ? player.getName() : player.getUniqueId().toString().substring(0, 8);
    }

    private String formatPlaytime(int ticks) {
        long totalMinutes = Math.max(0L, ticks) / 1200L;
        long hours = totalMinutes / 60L;
        long minutes = totalMinutes % 60L;
        return hours + "s " + minutes + "d";
    }

    private String formatDateTime(long epochMillis) {
        return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(DATE_TIME_FORMATTER);
    }

    private String formatDate(long epochMillis) {
        return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(DATE_FORMATTER);
    }
}
