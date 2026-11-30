package dev.dragonhearts;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

/** Death drops, health reset, and (optionally) sending the resource pack. */
public final class PlayerListener implements Listener {

    private final DragonHeartsPlugin plugin;

    public PlayerListener(DragonHeartsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getPlayer();
        Player killer = victim.getKiller();
        PlayerState state = plugin.state();

        boolean victimHasHeart = state.hasDragonHeart(victim);
        boolean killerHasHeart = killer != null && killer != victim && state.hasDragonHeart(killer);

        if (killer != null && killer != victim) {
            // Killing the holder of the Heart of The Dragon drops the fragment.
            if (victimHasHeart) {
                e.getDrops().add(plugin.items().create(ItemManager.Type.FRAGMENT));
            }
            // A holder killing anyone drops the Heart of the innocent.
            if (killerHasHeart) {
                e.getDrops().add(plugin.items().create(ItemManager.Type.INNOCENT_HEART));
            }
        }

        // Dying removes the Heart; max health is restored on respawn.
        if (victimHasHeart) {
            state.setDragonHeart(victim, false);
            state.setNeedsReset(victim, true);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        if (plugin.state().needsReset(p)) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                plugin.state().resetHealth(p);
                plugin.state().setNeedsReset(p, false);
            });
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();

        if (plugin.state().needsReset(p) && !p.isDead()) {
            plugin.state().resetHealth(p);
            plugin.state().setNeedsReset(p, false);
        }

        FileConfiguration c = plugin.getConfig();
        String url = c.getString("resource-pack.url", "");
        if (url != null && !url.isEmpty()) {
            String sha1 = c.getString("resource-pack.sha1", "");
            boolean force = c.getBoolean("resource-pack.force", false);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline()) {
                    return;
                }
                if (sha1 != null && sha1.length() == 40) {
                    p.setResourcePack(url, sha1, force);
                } else {
                    p.setResourcePack(url);
                }
            }, 20L);
        }
    }
}
