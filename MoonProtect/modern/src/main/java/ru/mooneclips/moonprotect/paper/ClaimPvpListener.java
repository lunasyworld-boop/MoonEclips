package ru.mooneclips.moonprotect.paper;

import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import ru.mooneclips.moonprotect.model.ClaimPermission;
import ru.mooneclips.moonprotect.model.ClaimRecord;
import ru.mooneclips.moonprotect.registry.ClaimRegistry;

import java.util.Map;
import java.util.EnumSet;
import java.util.UUID;

public final class ClaimPvpListener implements Listener {
    private final ClaimRegistry claims;
    public ClaimPvpListener(ClaimRegistry claims) { this.claims = claims; }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onPlayerDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Player attacker = null;
        if (event.getDamager() instanceof Player player) attacker = player;
        else if (event.getDamager() instanceof Projectile projectile
                && projectile.getShooter() instanceof Player player) attacker = player;
        if (attacker == null || attacker.hasPermission("moonprotect.admin")) return;
        ClaimRecord claim = claims.findAt(victim.getWorld().getUID(),
                victim.getLocation().getBlockX(), victim.getLocation().getBlockY(),
                victim.getLocation().getBlockZ());
        if (claim == null || claim.getOwnerId().equals(attacker.getUniqueId())) return;

        // PvP is enabled by default. A claim member can have PvP explicitly disabled
        // by being listed without the PVP permission.
        Map<UUID, EnumSet<ClaimPermission>> members = claim.getMembersSnapshot();
        EnumSet<ClaimPermission> rights = members.get(attacker.getUniqueId());
        if (rights != null && !rights.contains(ClaimPermission.PVP)) event.setCancelled(true);
    }
}
