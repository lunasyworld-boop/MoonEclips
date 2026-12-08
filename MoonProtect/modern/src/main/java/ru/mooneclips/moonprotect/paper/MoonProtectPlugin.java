package ru.mooneclips.moonprotect.paper;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;
import ru.mooneclips.moonprotect.model.*;
import ru.mooneclips.moonprotect.registry.ClaimRegistry;
import ru.mooneclips.moonprotect.storage.FlatFileClaimRepository;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class MoonProtectPlugin extends JavaPlugin implements Listener {
    private final ClaimRegistry claims = new ClaimRegistry();
    private final Map<UUID, UUID> selected = new HashMap<>();
    private final Map<UUID, UUID> selectedMember = new HashMap<>();
    private final Map<UUID, UUID> pendingMember = new java.util.concurrent.ConcurrentHashMap<>();
    private final Set<UUID> intro = new HashSet<>();
    private FlatFileClaimRepository repository;

    @Override public void onEnable() {
        saveDefaultConfig();
        repository = new FlatFileClaimRepository(new File(getDataFolder(), "claims.db"));
        try {
            for (ClaimRecord claim : repository.loadAll()) {
                if (!claims.add(claim)) throw new IOException("Invalid stored claim " + claim.getId());
            }
        } catch (Exception ex) {
            getLogger().severe("Claim data load failed; disabling plugin.");
            ex.printStackTrace();
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        Objects.requireNonNull(getCommand("pr")).setExecutor((sender, command, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Только игрок может использовать эту команду.");
                return true;
            }
            if (args.length == 0) {
                openMain(player);
                return true;
            }
            if (args[0].equalsIgnoreCase("add")) {
                addMemberCommand(player, args);
                return true;
            }
            player.sendMessage("§dMoonProtect §7» §fИспользование: §d/pr §7или §d/pr add <тип привата> <ник>");
            return true;
        });
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getPluginManager().registerEvents(new ClaimPvpListener(claims), this);
        Bukkit.getScheduler().runTaskTimer(this, this::maintenance, 20L, 1200L);
        getLogger().info("MoonProtect Paper 1.21.4 enabled; " + claims.snapshot().size() + " claims loaded.");
    }

    @Override public void onDisable() {
        if (repository != null) for (ClaimRecord claim : claims.snapshot()) save(claim);
    }

    private void save(ClaimRecord claim) {
        try { repository.save(claim); }
        catch (IOException ex) { getLogger().severe("Save failed: " + ex.getMessage()); }
    }

    private void remove(ClaimRecord claim) {
        try {
            repository.delete(claim.getId());
            claims.remove(claim.getId());
        } catch (IOException ex) { getLogger().severe("Delete failed: " + ex.getMessage()); }
    }

    private boolean admin(Player player) { return player.hasPermission("moonprotect.admin"); }

    private void sendClaimMessage(Player player, String message) {
        if (player != null && player.isOnline()) {
            player.sendMessage("§dMoonProtect §7» §f" + message);
            sound(player, Sound.UI_BUTTON_CLICK);
        }
    }

    private void broadcastClaimMessage(ClaimRecord claim, String message, Sound sound) {
        Set<UUID> recipients = new HashSet<>();
        recipients.add(claim.getOwnerId());
        recipients.addAll(claim.getMembersSnapshot().keySet());
        for (UUID id : recipients) {
            Player recipient = Bukkit.getPlayer(id);
            if (recipient != null && recipient.isOnline()) {
                recipient.sendMessage("§dMoonProtect §7» §f" + message);
                sound(recipient, sound);
            }
        }
    }

    private ProtectionTier parseTier(String input) {
        return switch (input.toLowerCase(Locale.ROOT)) {
            case "iron", "железо", "железный" -> ProtectionTier.IRON;
            case "gold", "золото", "золотой" -> ProtectionTier.GOLD;
            case "diamond", "алмаз", "алмазный" -> ProtectionTier.DIAMOND;
            case "emerald", "изумруд", "изумрудный" -> ProtectionTier.EMERALD;
            case "netherite", "незерит", "незеритовый" -> ProtectionTier.NETHERITE;
            default -> null;
        };
    }

    private void addMemberCommand(Player player, String[] args) {
        if (args.length != 3) {
            sendClaimMessage(player, "Использование: §d/pr add <тип привата> <ник>");
            sendClaimMessage(player, "Типы: iron, gold, diamond, emerald, netherite.");
            return;
        }
        ProtectionTier requestedTier = parseTier(args[1]);
        if (requestedTier == null) {
            sendClaimMessage(player, "Неизвестный тип привата. Используйте: iron, gold, diamond, emerald или netherite.");
            return;
        }
        List<ClaimRecord> matching = claims.snapshot().stream()
                .filter(claim -> claim.getOwnerId().equals(player.getUniqueId())
                        && claim.getTier() == requestedTier)
                .toList();
        if (matching.isEmpty()) {
            sendClaimMessage(player, "У вас нет привата типа " + requestedTier.name() + ".");
            return;
        }
        if (matching.size() > 1) {
            sendClaimMessage(player, "У вас несколько приватов этого типа. Выберите нужный через §d/pr §f→ Мои приваты.");
            return;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[2]);
        if (args[2].isBlank() || (!target.hasPlayedBefore() && !target.isOnline())) {
            sendClaimMessage(player, "Игрок не найден. Он должен хотя бы один раз зайти на сервер.");
            return;
        }
        ClaimRecord claim = matching.get(0);
        if (target.getUniqueId().equals(player.getUniqueId())) {
            sendClaimMessage(player, "Нельзя добавить самого себя.");
            return;
        }
        claim.grant(target.getUniqueId(), EnumSet.allOf(ClaimPermission.class));
        save(claim);
        sendClaimMessage(player, "Игрок §d" + (target.getName() == null ? args[2] : target.getName())
                + " §fдобавлен в " + requestedTier.name() + " приват.");
    }
    private ClaimRecord at(Block block) {
        return claims.findAt(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
    }
    private boolean allowed(Player player, ClaimRecord claim, ClaimPermission permission) {
        return admin(player) || claim.getOwnerId().equals(player.getUniqueId())
                || claim.hasPermission(player.getUniqueId(), permission);
    }
    private ProtectionTier tier(Material material) {
        return switch (material) {
            case IRON_BLOCK -> ProtectionTier.IRON;
            case GOLD_BLOCK -> ProtectionTier.GOLD;
            case DIAMOND_BLOCK -> ProtectionTier.DIAMOND;
            case EMERALD_BLOCK -> ProtectionTier.EMERALD;
            case NETHERITE_BLOCK -> ProtectionTier.NETHERITE;
            default -> null;
        };
    }
    private boolean anchor(ClaimRecord claim, Block block) {
        return claim.getAnchorX() == block.getX() && claim.getAnchorY() == block.getY()
                && claim.getAnchorZ() == block.getZ();
    }

    @EventHandler(ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlockPlaced();
        ClaimRecord existing = at(block);
        if (existing != null && !allowed(player, existing, ClaimPermission.BUILD)) {
            event.setCancelled(true);
            return;
        }
        ProtectionTier tier = tier(block.getType());
        if (tier == null) return;
        if (existing != null) { event.setCancelled(true); return; }

        long createdAt = System.currentTimeMillis();
        ClaimRecord created = new ClaimRecord(UUID.randomUUID(), player.getUniqueId(), tier,
                ClaimBounds.aroundBlock(block.getWorld().getUID(), block.getX(), block.getY(),
                        block.getZ(), tier.getSize()),
                block.getX(), block.getY(), block.getZ(), createdAt);
        if (tier == ProtectionTier.NETHERITE) created.setProtectedUntil(createdAt);
        if (!claims.add(created)) {
            event.setCancelled(true);
            player.sendMessage("§cMoonProtect: пересечение или лимит 5 приватов.");
            sound(player, Sound.BLOCK_NOTE_BLOCK_BASS);
            return;
        }
        try { repository.save(created); }
        catch (IOException ex) {
            claims.remove(created.getId());
            event.setCancelled(true);
            player.sendMessage("§cMoonProtect: ошибка сохранения привата.");
            return;
        }
        broadcastClaimMessage(created, "Приват создан: " + tier.getSize() + "×"
                + tier.getSize() + "×" + tier.getSize() + ".", Sound.ENTITY_PLAYER_LEVELUP);
    }

    @EventHandler(ignoreCancelled = true)
    public void breakBlock(BlockBreakEvent event) {
        Block block = event.getBlock();
        Player player = event.getPlayer();
        ClaimRecord claim = at(block);
        if (claim == null) {
            if (tier(block.getType()) != null) event.setCancelled(true);
            return;
        }
        if (anchor(claim, block)) {
            if (!claim.getOwnerId().equals(player.getUniqueId()) && !admin(player)) {
                event.setCancelled(true);
                return;
            }
            remove(claim);
            broadcastClaimMessage(claim, "Приват был разрушен игроком " + player.getName() + ".",
                    Sound.BLOCK_ANVIL_DESTROY);
            return;
        }
        if (!allowed(player, claim, ClaimPermission.BREAK)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void interact(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block == null || !event.getAction().isRightClick()) return;
        Player player = event.getPlayer();
        ClaimRecord claim = at(block);
        if (claim == null) return;

        if (anchor(claim, block) && claim.getTier() == ProtectionTier.NETHERITE
                && claim.getOwnerId().equals(player.getUniqueId())) {
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (hand.getType() == Material.NETHERITE_SCRAP) {
                depositScrap(player, claim, hand);
            } else {
                openMaintenance(player, claim);
            }
            event.setCancelled(true);
            return;
        }

        Material material = block.getType();
        boolean container = material.name().contains("CHEST") || material.name().contains("BARREL")
                || material.name().contains("SHULKER") || material == Material.HOPPER
                || material.name().contains("FURNACE") || material == Material.DISPENSER
                || material == Material.DROPPER || material == Material.BREWING_STAND;
        boolean mechanism = material.name().contains("DOOR") || material.name().contains("GATE")
                || material.name().contains("BUTTON") || material == Material.LEVER
                || material.name().contains("TRAPDOOR");
        ClaimPermission permission = container ? ClaimPermission.CONTAINERS
                : mechanism ? ClaimPermission.DOORS_AND_MECHANISMS : ClaimPermission.ENTITY_INTERACTION;
        if (!allowed(player, claim, permission)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void interactEntity(PlayerInteractEntityEvent event) {
        ClaimRecord claim = claims.findAt(event.getRightClicked().getWorld().getUID(),
                event.getRightClicked().getLocation().getBlockX(),
                event.getRightClicked().getLocation().getBlockY(),
                event.getRightClicked().getLocation().getBlockZ());
        if (claim != null && !allowed(event.getPlayer(), claim, ClaimPermission.ENTITY_INTERACTION)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void inventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        org.bukkit.Location location = event.getInventory().getLocation();
        if (location == null || location.getWorld() == null) return;
        ClaimRecord claim = claims.findAt(location.getWorld().getUID(),
                location.getBlockX(), location.getBlockY(), location.getBlockZ());
        if (claim != null && !allowed(player, claim, ClaimPermission.CONTAINERS)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void explosion(EntityExplodeEvent event) {
        // Only creepers are allowed to damage claim anchors; other explosions are blocked.
        if (!(event.getEntity() instanceof org.bukkit.entity.Creeper)) {
            event.blockList().removeIf(block -> at(block) != null);
            return;
        }
        Set<ClaimRecord> hit = new HashSet<>();
        for (Block block : event.blockList()) {
            ClaimRecord claim = at(block);
            if (claim != null) hit.add(claim);
        }
        for (ClaimRecord claim : hit) {
            if (claim.getTier() == ProtectionTier.NETHERITE) {
                event.blockList().removeIf(block -> at(block) == claim);
            } else if (claim.getTier() == ProtectionTier.EMERALD) {
                if (claim.getBlastDurability() > 0) {
                    claim.setBlastDurability(claim.getBlastDurability() - 1);
                    save(claim);
                    if (claim.getBlastDurability() > 0) {
                        event.blockList().removeIf(block -> at(block) == claim);
                    } else if (event.blockList().stream().anyMatch(block -> anchor(claim, block))) {
                        remove(claim);
                        broadcastClaimMessage(claim, "Ваш приват был разрушен крипером.", Sound.BLOCK_ANVIL_DESTROY);
                    }
                } else if (event.blockList().stream().anyMatch(block -> anchor(claim, block))) {
                    remove(claim);
                    broadcastClaimMessage(claim, "Ваш приват был разрушен крипером.", Sound.BLOCK_ANVIL_DESTROY);
                }
            } else if (event.blockList().stream().anyMatch(block -> anchor(claim, block))) {
                remove(claim);
                sendClaimMessage(Bukkit.getPlayer(claim.getOwnerId()), "Ваш приват был разрушен крипером.");
            }
        }
    }

    @EventHandler
    public void chat(AsyncPlayerChatEvent event) {
        UUID claimId = pendingMember.get(event.getPlayer().getUniqueId());
        if (claimId == null) return;
        event.setCancelled(true);
        String input = event.getMessage().trim();
        Bukkit.getScheduler().runTask(this, () -> {
            Player player = event.getPlayer();
            pendingMember.remove(player.getUniqueId());
            if (input.equalsIgnoreCase("cancel")) {
                player.sendMessage("§7Добавление участника отменено.");
                ClaimRecord current = claims.snapshot().stream()
                        .filter(item -> item.getId().equals(claimId)).findFirst().orElse(null);
                if (current != null) openMembers(player, current);
                return;
            }
            ClaimRecord claim = claims.snapshot().stream()
                    .filter(item -> item.getId().equals(claimId)).findFirst().orElse(null);
            if (claim == null || !claim.getOwnerId().equals(player.getUniqueId())) {
                player.sendMessage("§cПриват больше не найден.");
                return;
            }
            OfflinePlayer target = Bukkit.getOfflinePlayer(input);
            if (input.isBlank() || (!target.hasPlayedBefore() && !target.isOnline())) {
                player.sendMessage("§cИгрок не найден. Попробуйте добавить его после первого входа.");
                openMembers(player, claim);
                return;
            }
            if (target.getUniqueId().equals(claim.getOwnerId())) {
                player.sendMessage("§cНельзя добавить владельца в участники.");
                openMembers(player, claim);
                return;
            }
            claim.grant(target.getUniqueId(), EnumSet.allOf(ClaimPermission.class));
            save(claim);
            player.sendMessage("§aУчастник добавлен: " + input);
            openMembers(player, claim);
        });
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        intro.remove(id);
        selected.remove(id);
        selectedMember.remove(id);
        pendingMember.remove(id);
    }

    private void openMain(Player player) {
        if (intro.add(player.getUniqueId())) {
            sound(player, Sound.BLOCK_BEACON_ACTIVATE);
            String[] eclipseFrames = {"§8●", "§5◔", "§d◑", "§5◕", "§8●", "§d☾ MOONECLIPS"};
            for (int frame = 0; frame < eclipseFrames.length; frame++) {
                final int current = frame;
                Bukkit.getScheduler().runTaskLater(this, () -> {
                    if (player.isOnline()) {
                        player.sendTitle(eclipseFrames[current],
                                current == eclipseFrames.length - 1 ? "§fMOONPROTECT" : "§7Загрузка защиты",
                                0, 8, 2);
                        if (current == eclipseFrames.length - 1) sound(player, Sound.BLOCK_AMETHYST_BLOCK_CHIME);
                    }
                }, frame * 5L);
            }
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (player.isOnline()) mainMenu(player);
            }, 34L);
        } else mainMenu(player);
    }

    private void mainMenu(Player player) {
        Inventory inventory = Bukkit.createInventory(null, 27, Component.text("☾ MoonProtect"));
        fill(inventory);
        inventory.setItem(10, named(Material.IRON_BLOCK, "§dМои приваты"));
        inventory.setItem(12, named(Material.PLAYER_HEAD, "§dУчастники"));
        inventory.setItem(14, named(Material.COMPARATOR, "§dРазрешения"));
        inventory.setItem(16, named(Material.NETHERITE_SCRAP, "§dОбслуживание"));
        inventory.setItem(22, named(Material.BOOK, "§fИнформация"));
        player.openInventory(inventory);
        sound(player, Sound.BLOCK_AMETHYST_BLOCK_CHIME);
    }

    private void depositScrap(Player player, ClaimRecord claim, ItemStack hand) {
        if (!claim.getOwnerId().equals(player.getUniqueId()) && !admin(player)) return;
        int amount = hand.getAmount();
        if (amount <= 0) return;
        claim.setProtectedUntil(Math.max(System.currentTimeMillis(), claim.getProtectedUntil())
                + amount * 3_600_000L);
        claim.setDecayStartedAt(0L);
        claim.recordMaintenance(System.currentTimeMillis() + ":" + amount);
        hand.setAmount(0);
        save(claim);
        player.sendMessage("§dMoonProtect §7» §fЗащита продлена на " + amount + " ч.");
        sound(player, Sound.ENTITY_PLAYER_LEVELUP);
    }

    private void openMaintenance(Player player, ClaimRecord claim) {
        selected.put(player.getUniqueId(), claim.getId());
        Inventory inventory = Bukkit.createInventory(null, 27,
                Component.text("MoonProtect • Обслуживание"));
        fill(inventory);
        long left = Math.max(0, claim.getProtectedUntil() - System.currentTimeMillis());
        inventory.setItem(11, named(Material.CLOCK, "§dЗащита: " + (left / 3_600_000) + " ч "
                + ((left % 3_600_000) / 60_000) + " мин"));
        inventory.setItem(13, named(Material.NETHERITE_SCRAP, "§fДобавить время",
                "§7Нажмите, держа незеритовый скрап",
                "§71 незеритовый скрап = 1 час"));
        inventory.setItem(15, named(Material.AMETHYST_SHARD, "§fСтадия распада: " + stage(claim) + "/6"));
        List<String> historyLore = new ArrayList<>();
        List<String> history = claim.getMaintenanceHistorySnapshot();
        if (history.isEmpty()) historyLore.add("§7История пока пуста");
        else {
            java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("dd.MM HH:mm");
            for (int index = history.size() - 1; index >= 0; index--) {
                String[] parts = history.get(index).split(":", 2);
                try {
                    historyLore.add("§7" + format.format(new java.util.Date(Long.parseLong(parts[0])))
                            + " §f+" + parts[1] + " ч");
                } catch (RuntimeException ignored) { historyLore.add("§7Запись обслуживания"); }
            }
        }
        inventory.setItem(17, named(Material.BOOK, "§dИстория обслуживания",
                historyLore.toArray(new String[0])));
        inventory.setItem(22, named(Material.ARROW, "§fНазад"));
        player.openInventory(inventory);
    }

    private int stage(ClaimRecord claim) {
        if (claim.getProtectedUntil() > System.currentTimeMillis() || claim.getDecayStartedAt() == 0) return 6;
        return Math.max(0, 6 - (int) ((System.currentTimeMillis() - claim.getDecayStartedAt()) / 600_000L));
    }

    private void maintenance() {
        long now = System.currentTimeMillis();
        for (ClaimRecord claim : claims.snapshot()) {
            if (claim.getTier() != ProtectionTier.NETHERITE) continue;
            if (claim.getProtectedUntil() > 0 && now >= claim.getProtectedUntil()
                    && claim.getDecayStartedAt() == 0) {
                claim.setDecayStartedAt(now);
                save(claim);
            }
            if (claim.getDecayStartedAt() > 0 && now - claim.getDecayStartedAt() >= 3_600_000L) {
                org.bukkit.World world = Bukkit.getWorld(claim.getBounds().getWorldId());
                if (world != null) world.getBlockAt(claim.getAnchorX(), claim.getAnchorY(),
                        claim.getAnchorZ()).setType(Material.AIR);
                remove(claim);
            }
        }
    }

    private void fill(Inventory inventory) {
        ItemStack pane = named(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int slot = 0; slot < inventory.getSize(); slot++) inventory.setItem(slot, pane);
    }

    private ItemStack named(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        var meta = item.getItemMeta();
        meta.setDisplayName(name);
        if (lore.length > 0) meta.setLore(Arrays.asList(lore));
        item.setItemMeta(meta);
        return item;
    }

    private void sound(Player player, Sound sound) {
        if (getConfig().getBoolean("sounds.enabled", true)) {
            player.playSound(player.getLocation(), sound,
                    getConfig().getInt("sounds.volume", 70) / 100f, 1f);
        }
    }

    private ClaimRecord selectedClaim(Player player) {
        UUID id = selected.get(player.getUniqueId());
        if (id == null) return null;
        return claims.snapshot().stream().filter(claim -> claim.getId().equals(id))
                .findFirst().orElse(null);
    }

    private boolean owns(Player player, ClaimRecord claim) {
        return claim != null && (claim.getOwnerId().equals(player.getUniqueId()) || admin(player));
    }

    private void openClaims(Player player) {
        Inventory inventory = Bukkit.createInventory(null, 54, Component.text("MoonProtect • Мои приваты"));
        fill(inventory);
        int slot = 0;
        for (ClaimRecord claim : claims.snapshot()) {
            if (!owns(player, claim) || slot >= 45) continue;
            inventory.setItem(slot++, named(Material.valueOf(claim.getTier().getMaterialName()),
                    "§d" + claim.getTier().name() + " §7" + claim.getTier().getSize() + "³",
                    "§7Мир: " + claim.getBounds().getWorldId(),
                    "§7Нажмите для управления"));
        }
        inventory.setItem(49, named(Material.ARROW, "§fНазад"));
        player.openInventory(inventory);
    }

    private void openClaimManage(Player player, ClaimRecord claim) {
        selected.put(player.getUniqueId(), claim.getId());
        Inventory inventory = Bukkit.createInventory(null, 27, Component.text("MoonProtect • Управление"));
        fill(inventory);
        inventory.setItem(10, named(Material.PLAYER_HEAD, "§dУчастники"));
        inventory.setItem(12, named(Material.COMPARATOR, "§dРазрешения участников"));
        inventory.setItem(14, named(Material.NETHERITE_SCRAP, "§dОбслуживание",
                "§7Доступно для незеритового привата"));
        inventory.setItem(16, named(Material.TNT, "§cУдалить приват"));
        inventory.setItem(22, named(Material.ARROW, "§fНазад"));
        player.openInventory(inventory);
    }

    private void openMembers(Player player, ClaimRecord claim) {
        Inventory inventory = Bukkit.createInventory(null, 54, Component.text("MoonProtect • Участники"));
        fill(inventory);
        int slot = 0;
        for (UUID memberId : claim.getMembersSnapshot().keySet()) {
            if (slot >= 45) break;
            OfflinePlayer offline = Bukkit.getOfflinePlayer(memberId);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(offline);
            meta.setDisplayName("§d" + (offline.getName() == null ? memberId.toString() : offline.getName()));
            meta.setLore(List.of("§7Нажмите для настройки прав", "§cShift+ПКМ: удалить участника"));
            head.setItemMeta(meta);
            inventory.setItem(slot++, head);
        }
        inventory.setItem(49, named(Material.EMERALD, "§aДобавить участника"));
        inventory.setItem(53, named(Material.ARROW, "§fНазад"));
        player.openInventory(inventory);
    }

    private void openPermissions(Player player, ClaimRecord claim, UUID memberId) {
        OfflinePlayer offline = Bukkit.getOfflinePlayer(memberId);
        EnumSet<ClaimPermission> rights = claim.getMembersSnapshot().getOrDefault(memberId,
                EnumSet.noneOf(ClaimPermission.class));
        Inventory inventory = Bukkit.createInventory(null, 27, Component.text("MoonProtect • Права"));
        fill(inventory);
        ClaimPermission[] permissions = ClaimPermission.values();
        Material[] icons = {Material.GRASS_BLOCK, Material.IRON_PICKAXE, Material.CHEST,
                Material.OAK_DOOR, Material.LEAD, Material.IRON_SWORD};
        for (int index = 0; index < permissions.length; index++) {
            ClaimPermission permission = permissions[index];
            boolean enabled = rights.contains(permission);
            inventory.setItem(10 + index, named(enabled ? Material.LIME_DYE : Material.GRAY_DYE,
                    (enabled ? "§aВключено: " : "§cВыключено: ") + permissionLabel(permission),
                    "§7Нажмите, чтобы переключить"));
        }
        inventory.setItem(22, named(Material.ARROW, "§fНазад"));
        player.openInventory(inventory);
        selectedMember.put(player.getUniqueId(), memberId);
    }

    private String permissionLabel(ClaimPermission permission) {
        return switch (permission) {
            case BUILD -> "Строительство";
            case BREAK -> "Ломание блоков";
            case CONTAINERS -> "Контейнеры";
            case DOORS_AND_MECHANISMS -> "Двери и механизмы";
            case ENTITY_INTERACTION -> "Взаимодействие с существами";
            case PVP -> "PvP";
        };
    }

    private void togglePermission(Player player, ClaimRecord claim, UUID memberId, int index) {
        if (index < 0 || index >= ClaimPermission.values().length) return;
        ClaimPermission permission = ClaimPermission.values()[index];
        EnumSet<ClaimPermission> rights = claim.getMembersSnapshot().getOrDefault(memberId,
                EnumSet.noneOf(ClaimPermission.class));
        if (rights.contains(permission)) rights.remove(permission);
        else rights.add(permission);
        claim.grant(memberId, rights);
        save(claim);
        openPermissions(player, claim, memberId);
    }

    @EventHandler
    public void click(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();
        if (!title.contains("MoonProtect")) return;
        event.setCancelled(true);
        if (event.getClickedInventory() == null || event.getClickedInventory() != event.getView().getTopInventory()) return;
        int slot = event.getRawSlot();
        sound(player, Sound.UI_BUTTON_CLICK);
        ClaimRecord claim = selectedClaim(player);

        if (title.contains("Мои приваты")) {
            if (slot == 49) mainMenu(player);
            else if (slot >= 0 && slot < 45) {
                List<ClaimRecord> own = claims.snapshot().stream().filter(item -> owns(player, item)).toList();
                if (slot < own.size()) openClaimManage(player, own.get(slot));
            }
            return;
        }
        if (title.contains("Участники")) {
            if (!owns(player, claim)) { mainMenu(player); return; }
            if (slot == 53) openClaimManage(player, claim);
            else if (slot == 49) {
                pendingMember.put(player.getUniqueId(), claim.getId());
                player.closeInventory();
                player.sendMessage("§dMoonProtect §7» §fВведите ник игрока в чат. Для отмены напишите cancel.");
            } else if (slot >= 0 && slot < 45) {
                List<UUID> members = new ArrayList<>(claim.getMembersSnapshot().keySet());
                if (slot < members.size()) {
                    UUID memberId = members.get(slot);
                    if (event.isShiftClick() && event.isRightClick()) {
                        claim.revoke(memberId);
                        save(claim);
                        openMembers(player, claim);
                    } else openPermissions(player, claim, memberId);
                }
            }
            return;
        }
        if (title.contains("Права")) {
            UUID memberId = selectedMember.get(player.getUniqueId());
            if (!owns(player, claim) || memberId == null) { mainMenu(player); return; }
            if (slot == 22) openMembers(player, claim);
            else if (slot >= 10 && slot <= 15) togglePermission(player, claim, memberId, slot - 10);
            return;
        }
        if (title.contains("Подтверждение")) {
            if (slot == 11 && owns(player, claim)) {
                org.bukkit.World world = Bukkit.getWorld(claim.getBounds().getWorldId());
                if (world != null) world.getBlockAt(claim.getAnchorX(), claim.getAnchorY(),
                        claim.getAnchorZ()).setType(Material.AIR);
                remove(claim);
                broadcastClaimMessage(claim, "Приват удалён.", Sound.BLOCK_ANVIL_DESTROY);
                sound(player, Sound.BLOCK_ANVIL_DESTROY);
                mainMenu(player);
            } else mainMenu(player);
            return;
        }
        if (title.contains("Управление")) {
            if (!owns(player, claim)) { mainMenu(player); return; }
            if (slot == 10) openMembers(player, claim);
            else if (slot == 12) {
                Map<UUID, EnumSet<ClaimPermission>> members = claim.getMembersSnapshot();
                if (members.isEmpty()) player.sendMessage("§7В привате пока нет участников.");
                else openPermissions(player, claim, members.keySet().iterator().next());
            } else if (slot == 14 && claim.getTier() == ProtectionTier.NETHERITE) openMaintenance(player, claim);
            else if (slot == 16) {
                Inventory confirm = Bukkit.createInventory(null, 27,
                        Component.text("MoonProtect • Подтверждение"));
                fill(confirm);
                confirm.setItem(11, named(Material.RED_CONCRETE, "§cДа, удалить приват"));
                confirm.setItem(15, named(Material.LIME_CONCRETE, "§aОтмена"));
                player.openInventory(confirm);
            } else if (slot == 22) openClaims(player);
            return;
        }
        if (title.contains("Обслуживание")) {
            if (slot == 22) openClaimManage(player, claim);
            else if (slot == 13) {
                ItemStack hand = player.getInventory().getItemInMainHand();
                if (hand.getType() == Material.NETHERITE_SCRAP) depositScrap(player, claim, hand);
                else player.sendMessage("§cВозьмите незеритовый скрап в основную руку.");
                openMaintenance(player, claim);
            }
            return;
        }
        if (title.equals("☾ MoonProtect")) {
            if (slot == 10) openClaims(player);
            else if (slot == 12 || slot == 14) openClaims(player);
            else if (slot == 16) {
                ClaimRecord netherite = claims.snapshot().stream()
                        .filter(item -> item.getOwnerId().equals(player.getUniqueId())
                                && item.getTier() == ProtectionTier.NETHERITE).findFirst().orElse(null);
                if (netherite != null) {
                    selected.put(player.getUniqueId(), netherite.getId());
                    openMaintenance(player, netherite);
                } else player.sendMessage("§cУ вас нет незеритового привата.");
            } else if (slot == 22) player.sendMessage("§dMoonProtect §7» §fЛимит: 5 приватов. Размеры: 5, 7, 10, 15 и 20 блоков.");
        }
    }

    @EventHandler
    public void drag(InventoryDragEvent event) {
        if (event.getView().getTitle().contains("MoonProtect")) event.setCancelled(true);
    }
}
