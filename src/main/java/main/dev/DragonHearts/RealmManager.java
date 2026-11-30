package dev.dragonhearts;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** The Dragon Realm: a small void world with an obsidian platform and the Dragon Wisp. */
public final class RealmManager implements Listener {

    private static final int PLATFORM_Y = 64;

    private final DragonHeartsPlugin plugin;
    private final MiniMessage mm = MiniMessage.miniMessage();
    private final Map<UUID, Location> returnPoints = new HashMap<>();
    private final Map<UUID, Integer> dialogueIndex = new HashMap<>();

    private World world;
    private Location spawn;
    private Location wispCenter;
    private double wispSize = 4.0;
    private Interaction hitbox;
    private TextDisplay label;
    private BukkitTask task;
    private int tick;

    public RealmManager(DragonHeartsPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isReady() {
        return world != null;
    }

    public boolean isInRealm(Player p) {
        return world != null && p.getWorld().equals(world);
    }

    // ------------------------------------------------------------------
    // Setup / teardown
    // ------------------------------------------------------------------

    public void load() {
        FileConfiguration c = plugin.getConfig();
        String name = c.getString("realm.world-name", "dragon_realm");

        world = Bukkit.getWorld(name);
        if (world == null) {
            WorldCreator creator = new WorldCreator(name);
            creator.generator(new VoidGenerator());
            creator.environment(World.Environment.NORMAL);
            creator.generateStructures(false);
            world = creator.createWorld();
        }
        if (world == null) {
            plugin.getLogger().warning("Could not create the Dragon Realm world '" + name + "'.");
            return;
        }

        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        world.setTime(18000);
        world.setStorm(false);

        spawn = new Location(world, 0.5, PLATFORM_Y + 1, 6.5, 180f, 0f);
        world.setSpawnLocation(0, PLATFORM_Y + 1, 6);

        // Keep the area around the platform loaded so the Wisp never disappears.
        for (int cx = -2; cx <= 1; cx++) {
            for (int cz = -2; cz <= 1; cz++) {
                world.addPluginChunkTicket(cx, cz, plugin);
            }
        }

        buildPlatform();
        spawnWisp();

        if (task != null) {
            task.cancel();
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tickRealm, 20L, 4L);
    }

    public void reload() {
        if (world != null) {
            spawnWisp();
        }
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        despawnWisp();
        if (world != null) {
            world.removePluginChunkTickets(plugin);
        }
    }

    private void buildPlatform() {
        int r = Math.min(24, plugin.getConfig().getInt("realm.platform-radius", 10));
        if (world.getBlockAt(0, PLATFORM_Y, 0).getType() != Material.AIR) {
            return; // already built
        }

        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                int d = x * x + z * z;
                if (d > r * r) {
                    continue;
                }
                Material m;
                if (d > (r - 1) * (r - 1)) {
                    m = Material.CRYING_OBSIDIAN;
                } else if (((x + z) & 1) == 0) {
                    m = Material.OBSIDIAN;
                } else {
                    m = Material.POLISHED_BLACKSTONE;
                }
                world.getBlockAt(x, PLATFORM_Y, z).setType(m, false);
            }
        }

        // Four lit pillars so the realm is not pitch black.
        if (r >= 8) {
            int[][] offsets = {{6, 6}, {-6, 6}, {6, -6}, {-6, -6}};
            for (int[] o : offsets) {
                for (int y = 1; y <= 3; y++) {
                    world.getBlockAt(o[0], PLATFORM_Y + y, o[1]).setType(Material.CRYING_OBSIDIAN, false);
                }
                world.getBlockAt(o[0], PLATFORM_Y + 4, o[1]).setType(Material.SOUL_LANTERN, false);
            }
        }
    }

    // ------------------------------------------------------------------
    // The Dragon Wisp
    // ------------------------------------------------------------------

    private void spawnWisp() {
        despawnWisp();

        final double size = plugin.getConfig().getDouble("wisp.size", 4.0);
        wispSize = size;
        wispCenter = new Location(world, 0.5, PLATFORM_Y + 1 + size / 2.0 + 1.0, -2.5);

        Location feet = wispCenter.clone().subtract(0, size / 2.0, 0);
        hitbox = world.spawn(feet, Interaction.class, i -> {
            i.setInteractionWidth((float) size);
            i.setInteractionHeight((float) size);
            i.setPersistent(false);
        });

        Location labelLoc = wispCenter.clone().add(0, size / 2.0 + 0.7, 0);
        label = world.spawn(labelLoc, TextDisplay.class, t -> {
            t.text(Component.text("DRAGON WISP", NamedTextColor.DARK_PURPLE, TextDecoration.BOLD));
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setPersistent(false);
        });
    }

    private void despawnWisp() {
        if (hitbox != null) {
            hitbox.remove();
            hitbox = null;
        }
        if (label != null) {
            label.remove();
            label = null;
        }
    }

    private void tickRealm() {
        tick++;
        if (world == null) {
            return;
        }

        // Every ~10 seconds make sure the Wisp still exists.
        if (tick % 50 == 0 && (hitbox == null || !hitbox.isValid())) {
            spawnWisp();
        }

        if (world.getPlayers().isEmpty()) {
            return;
        }

        emitParticles();

        // Rescue anyone who falls off the platform.
        if (tick % 5 == 0) {
            for (Player p : world.getPlayers()) {
                if (p.getLocation().getY() < PLATFORM_Y - 25) {
                    p.teleport(spawn);
                }
            }
        }
    }

    /** Dark gray and dark purple particles in a sphere around the Wisp. */
    private void emitParticles() {
        Particle.DustOptions gray = new Particle.DustOptions(Color.fromRGB(64, 64, 64), 2.0f);
        Particle.DustOptions purple = new Particle.DustOptions(Color.fromRGB(60, 0, 90), 2.0f);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        double radius = wispSize / 2.0;

        for (int i = 0; i < 16; i++) {
            double u = rnd.nextDouble() * 2 - 1;
            double theta = rnd.nextDouble() * Math.PI * 2;
            double s = Math.sqrt(1 - u * u);
            double rad = radius * (0.55 + 0.45 * rnd.nextDouble());

            double x = wispCenter.getX() + rad * s * Math.cos(theta);
            double y = wispCenter.getY() + rad * u;
            double z = wispCenter.getZ() + rad * s * Math.sin(theta);

            world.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, (i % 2 == 0) ? gray : purple);
        }
    }

    @EventHandler
    public void onWispInteract(PlayerInteractEntityEvent e) {
        if (hitbox == null || !e.getRightClicked().getUniqueId().equals(hitbox.getUniqueId())) {
            return;
        }
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) {
            return;
        }

        Player p = e.getPlayer();
        ItemStack held = p.getInventory().getItemInMainHand();

        if (plugin.items().identify(held) == ItemManager.Type.FRAGMENT) {
            onFragmentOffered(p, held);
            return;
        }

        List<String> lines = plugin.getConfig().getStringList("wisp.dialogue");
        if (lines.isEmpty()) {
            return;
        }
        int idx = dialogueIndex.merge(p.getUniqueId(), 1, Integer::sum) - 1;
        String prefix = plugin.getConfig().getString("wisp.prefix", "");
        p.sendMessage(mm.deserialize(prefix + lines.get(idx % lines.size())));
    }

    /**
     * TODO: this is where "what you can do with the fragment" goes.
     * Right now it only sends a placeholder message.
     */
    private void onFragmentOffered(Player p, ItemStack fragment) {
        p.sendMessage(plugin.msg("wisp-fragment"));
    }

    // ------------------------------------------------------------------
    // Teleporting
    // ------------------------------------------------------------------

    public void enter(Player p) {
        returnPoints.put(p.getUniqueId(), p.getLocation().clone());
        p.teleport(spawn);
        p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.5f);
        p.sendMessage(plugin.msg("realm-enter"));
    }

    public void leave(Player p) {
        Location back = returnPoints.remove(p.getUniqueId());
        if (back == null || back.getWorld() == null) {
            Location bed = p.getRespawnLocation();
            back = bed != null ? bed : Bukkit.getWorlds().get(0).getSpawnLocation();
        }
        p.teleport(back);
        p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.8f);
        p.sendMessage(plugin.msg("realm-leave"));
    }

    // ------------------------------------------------------------------
    // Protection
    // ------------------------------------------------------------------

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        if (world != null && e.getBlock().getWorld().equals(world)
                && !e.getPlayer().hasPermission("dragonhearts.admin")) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent e) {
        if (world != null && e.getBlock().getWorld().equals(world)
                && !e.getPlayer().hasPermission("dragonhearts.admin")) {
            e.setCancelled(true);
        }
    }

    /** Generates nothing: an empty void world. */
    public static final class VoidGenerator extends ChunkGenerator {
        @Override
        public Location getFixedSpawnLocation(World world, Random random) {
            return new Location(world, 0.5, PLATFORM_Y + 1, 6.5);
        }
    }
}
