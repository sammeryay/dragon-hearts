package dev.dragonhearts;

import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

/** Small helper that stores who holds the Heart of The Dragon and handles max health. */
public final class PlayerState {

    private final DragonHeartsPlugin plugin;
    private final NamespacedKey heartKey;
    private final NamespacedKey resetKey;

    public PlayerState(DragonHeartsPlugin plugin) {
        this.plugin = plugin;
        this.heartKey = new NamespacedKey(plugin, "has_dragon_heart");
        this.resetKey = new NamespacedKey(plugin, "needs_health_reset");
    }

    public boolean hasDragonHeart(Player p) {
        return p.getPersistentDataContainer().has(heartKey, PersistentDataType.BYTE);
    }

    public void setDragonHeart(Player p, boolean value) {
        if (value) {
            p.getPersistentDataContainer().set(heartKey, PersistentDataType.BYTE, (byte) 1);
        } else {
            p.getPersistentDataContainer().remove(heartKey);
        }
    }

    public boolean needsReset(Player p) {
        return p.getPersistentDataContainer().has(resetKey, PersistentDataType.BYTE);
    }

    public void setNeedsReset(Player p, boolean value) {
        if (value) {
            p.getPersistentDataContainer().set(resetKey, PersistentDataType.BYTE, (byte) 1);
        } else {
            p.getPersistentDataContainer().remove(resetKey);
        }
    }

    public double defaultMaxHealth() {
        return plugin.getConfig().getDouble("default-max-health", 20.0);
    }

    public double getBaseMaxHealth(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        return a == null ? defaultMaxHealth() : a.getBaseValue();
    }

    public double getEffectiveMaxHealth(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        return a == null ? defaultMaxHealth() : a.getValue();
    }

    public void setBaseMaxHealth(Player p, double value) {
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        if (a == null) {
            return;
        }
        a.setBaseValue(value);
        double effective = a.getValue();
        if (p.getHealth() > effective) {
            p.setHealth(effective);
        }
    }

    /** Puts max health back to the default and fully heals. */
    public void resetHealth(Player p) {
        setBaseMaxHealth(p, defaultMaxHealth());
        p.setHealth(Math.min(defaultMaxHealth(), getEffectiveMaxHealth(p)));
    }
}
