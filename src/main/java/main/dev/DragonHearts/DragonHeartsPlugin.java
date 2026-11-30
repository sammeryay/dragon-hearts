package dev.dragonhearts;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class DragonHeartsPlugin extends JavaPlugin {

    private final MiniMessage mm = MiniMessage.miniMessage();
    private ItemManager items;
    private PlayerState state;
    private RealmManager realm;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.items = new ItemManager(this);
        this.state = new PlayerState(this);
        this.realm = new RealmManager(this);

        getServer().getPluginManager().registerEvents(new ItemListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);
        getServer().getPluginManager().registerEvents(realm, this);

        DragonHeartsCommand command = new DragonHeartsCommand(this);
        PluginCommand pc = getCommand("dragonhearts");
        if (pc != null) {
            pc.setExecutor(command);
            pc.setTabCompleter(command);
        }

        // Create/load the Dragon Realm once the server has finished starting.
        Bukkit.getScheduler().runTask(this, realm::load);
    }

    @Override
    public void onDisable() {
        if (realm != null) {
            realm.shutdown();
        }
    }

    public void reload() {
        reloadConfig();
        realm.reload();
    }

    public ItemManager items() {
        return items;
    }

    public PlayerState state() {
        return state;
    }

    public RealmManager realm() {
        return realm;
    }

    /** Reads messages.<key> from config.yml and parses it as MiniMessage. */
    public Component msg(String key) {
        String raw = getConfig().getString("messages." + key, "<red>Missing message: " + key);
        return mm.deserialize(raw);
    }
}
