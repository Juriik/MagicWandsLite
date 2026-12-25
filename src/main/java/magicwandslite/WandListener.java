package magicwandslite;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Keyed;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Clicks, hits and crafting. */
final class WandListener implements Listener {
    private final MagicWandsLite plugin;
    private final Map<UUID, Long> lastClick = new HashMap<>();

    WandListener(MagicWandsLite plugin) {
        this.plugin = plugin;
    }

    /** The server sometimes sends two events for one click. */
    private boolean repeated(Player p) {
        long now = System.currentTimeMillis();
        Long last = lastClick.put(p.getUniqueId(), now);
        return last != null && now - last < 100;
    }

    // A click into the air arrives already cancelled, so ignoreCancelled must not be used here.
    @EventHandler
    public void onClick(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() == Action.PHYSICAL || !plugin.holds(p)) return;
        boolean cast = e.getAction() == Action.LEFT_CLICK_AIR || e.getAction() == Action.LEFT_CLICK_BLOCK;
        // Doors and chests still open.
        if (!cast && e.getClickedBlock() != null && !p.isSneaking() && e.useInteractedBlock() != Event.Result.DENY
                && e.getClickedBlock().getType().isInteractable()) return;
        e.setCancelled(true);
        if (repeated(p)) return;
        if (cast) plugin.cast(p);
        else plugin.change(p);
    }

    /** Hitting somebody with the wand casts a spell instead. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPunch(EntityDamageByEntityEvent e) {
        if (plugin.hitting || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!(e.getDamager() instanceof Player p) || !plugin.holds(p)) return;
        e.setCancelled(true);
        if (!repeated(p)) plugin.cast(p);
    }

    /** The shield stops arrows and halves other blows; spells are handled when they fly. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDefence(EntityDamageByEntityEvent e) {
        if (plugin.hitting || !(e.getEntity() instanceof Player p) || !plugin.shielded(p)) return;
        if (e.getDamager() instanceof Projectile shot) {
            e.setCancelled(true);
            plugin.shieldHit(p, shot.getLocation());
            shot.remove();
        } else {
            e.setDamage(e.getDamage() * 0.5);
        }
    }

    /** Nobody cancelled the hit of a spell. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (plugin.hitting) plugin.allowed = true;
    }

    /** Every crafted wand is a new one, otherwise they would stack. */
    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        if (!(e.getRecipe() instanceof Keyed recipe) || !recipe.getKey().getNamespace().equals("magicwandslite")) return;
        boolean may = e.getViewers().isEmpty() || e.getViewers().get(0).hasPermission("magicwandslite.craft");
        e.getInventory().setResult(may ? plugin.wand() : null);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastClick.remove(e.getPlayer().getUniqueId());
        plugin.forget(e.getPlayer());
    }
}
