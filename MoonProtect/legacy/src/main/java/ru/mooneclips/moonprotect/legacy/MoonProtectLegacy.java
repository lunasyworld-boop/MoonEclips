package ru.mooneclips.moonprotect.legacy;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.plugin.java.JavaPlugin;
import ru.mooneclips.moonprotect.model.ClaimBounds;
import ru.mooneclips.moonprotect.model.ClaimPermission;
import ru.mooneclips.moonprotect.model.ClaimRecord;
import ru.mooneclips.moonprotect.model.ProtectionTier;
import ru.mooneclips.moonprotect.registry.ClaimRegistry;

import java.util.EnumSet;
import java.util.UUID;

public final class MoonProtectLegacy extends JavaPlugin implements Listener {
    private final ClaimRegistry claims = new ClaimRegistry();

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("MoonProtect legacy adapter enabled. Claims are currently session-only.");
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        Player player = event.getPlayer();
        ClaimRecord existing = claims.findAt(block.getWorld().getUID(),
                block.getX(), block.getY(), block.getZ());
        if (existing != null) {
            if (!existing.getOwnerId().equals(player.getUniqueId())
                    && !existing.hasPermission(player.getUniqueId(), ClaimPermission.BUILD)) {
                event.setCancelled(true);
            }
            return;
        }
        ProtectionTier tier = tierFor(block.getType());
        if (tier == null) return;
        ClaimBounds bounds = ClaimBounds.aroundBlock(block.getWorld().getUID(),
                block.getX(), block.getY(), block.getZ(), tier.getSize());
        ClaimRecord claim = new ClaimRecord(UUID.randomUUID(), player.getUniqueId(), tier, bounds,
                block.getX(), block.getY(), block.getZ(), System.currentTimeMillis());
        if (!claims.add(claim)) {
            event.setCancelled(true);
            player.sendMessage("§cMoonProtect: приваты пересекаются или достигнут лимит в 5.");
            return;
        }
        player.sendMessage("§dMoonProtect §7» §fПриват создан: §d" + tier.getSize() + "x"
                + tier.getSize() + "x" + tier.getSize());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        ClaimRecord claim = claims.findAt(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        if (claim == null) {
            ProtectionTier tier = tierFor(block.getType());
            if (tier != null) {
                // A claim anchor may only be removed by its recorded owner.
                event.setCancelled(true);
            }
            return;
        }
        if (isAnchor(claim, block)) {
            if (!claim.getOwnerId().equals(event.getPlayer().getUniqueId())) {
                event.setCancelled(true);
                return;
            }
            claims.remove(claim.getId());
            return;
        }
        if (!claim.getOwnerId().equals(event.getPlayer().getUniqueId())
                && !claim.hasPermission(event.getPlayer().getUniqueId(), ClaimPermission.BREAK)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getClickedBlock() == null) return;
        Block block = event.getClickedBlock();
        ClaimRecord claim = claims.findAt(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        if (claim == null || claim.getOwnerId().equals(event.getPlayer().getUniqueId())) return;
        Material type = block.getType();
        boolean container = type == Material.CHEST || type == Material.TRAPPED_CHEST
                || type == Material.FURNACE || type == Material.DISPENSER
                || type == Material.DROPPER || type == Material.HOPPER;
        boolean door = type.name().contains("DOOR") || type.name().contains("GATE")
                || type.name().contains("BUTTON") || type.name().contains("LEVER");
        ClaimPermission permission = container ? ClaimPermission.CONTAINERS
                : door ? ClaimPermission.DOORS_AND_MECHANISMS : ClaimPermission.ENTITY_INTERACTION;
        if (!claim.hasPermission(event.getPlayer().getUniqueId(), permission)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplosion(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> claims.findAt(block.getWorld().getUID(),
                block.getX(), block.getY(), block.getZ()) != null);
    }

    private boolean isAnchor(ClaimRecord claim, Block block) {
        return claim.getAnchorX() == block.getX() && claim.getAnchorY() == block.getY()
                && claim.getAnchorZ() == block.getZ();
    }

    private ProtectionTier tierFor(Material material) {
        String name = material.name();
        for (ProtectionTier tier : ProtectionTier.values()) {
            if (tier.getLegacyMaterialName().equals(name)) return tier;
        }
        return null;
    }
}
