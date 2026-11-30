package dev.dragonhearts;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Arrays;
import java.util.List;

public final class DragonHeartsCommand implements CommandExecutor, TabCompleter {

    private final DragonHeartsPlugin plugin;

    public DragonHeartsCommand(DragonHeartsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!sender.hasPermission("dragonhearts.admin")) {
            sender.sendMessage(plugin.msg("no-permission"));
            return true;
        }
        if (args.length == 0) {
            usage(sender);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "give" -> give(sender, args);
            case "reload" -> {
                plugin.reload();
                sender.sendMessage(Component.text("DragonHearts reloaded.", NamedTextColor.GREEN));
            }
            case "realm" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage(Component.text("Players only.", NamedTextColor.RED));
                    return true;
                }
                if (!plugin.realm().isReady()) {
                    p.sendMessage(plugin.msg("realm-unavailable"));
                } else if (plugin.realm().isInRealm(p)) {
                    plugin.realm().leave(p);
                } else {
                    plugin.realm().enter(p);
                }
            }
            case "reset" -> {
                Player target = args.length >= 2 ? Bukkit.getPlayer(args[1])
                        : (sender instanceof Player p ? p : null);
                if (target == null) {
                    sender.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
                    return true;
                }
                plugin.state().setDragonHeart(target, false);
                plugin.state().setNeedsReset(target, false);
                plugin.state().resetHealth(target);
                sender.sendMessage(Component.text("Reset " + target.getName() + ".", NamedTextColor.GREEN));
            }
            default -> usage(sender);
        }
        return true;
    }

    private void give(CommandSender sender, String[] args) {
        if (!canGive(sender)) {
            sender.sendMessage(plugin.msg("no-permission"));
            return;
        }
        if (args.length < 2) {
            usage(sender);
            return;
        }
        ItemManager.Type type = ItemManager.Type.fromId(args[1]);
        if (type == null) {
            sender.sendMessage(Component.text("Unknown item. Use dragon_heart, fragment or innocent_heart.",
                    NamedTextColor.RED));
            return;
        }
        Player target = args.length >= 3 ? Bukkit.getPlayer(args[2])
                : (sender instanceof Player p ? p : null);
        if (target == null) {
            sender.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }
        int amount = 1;
        if (args.length >= 4) {
            try {
                amount = Math.max(1, Math.min(64, Integer.parseInt(args[3])));
            } catch (NumberFormatException ignored) {
                amount = 1;
            }
        }

        for (int i = 0; i < amount; i++) {
            ItemStack item = plugin.items().create(type);
            for (ItemStack leftover : target.getInventory().addItem(item).values()) {
                target.getWorld().dropItemNaturally(target.getLocation(), leftover);
            }
        }
        sender.sendMessage(Component.text("Gave " + amount + "x " + type.id + " to " + target.getName() + ".",
                NamedTextColor.GREEN));
    }

    /** Only the names in give-restricted-to may give items (console always can). */
    private boolean canGive(CommandSender sender) {
        if (!(sender instanceof Player p)) {
            return true;
        }
        List<String> allowed = plugin.getConfig().getStringList("give-restricted-to");
        if (allowed.isEmpty()) {
            return true;
        }
        return allowed.stream().anyMatch(n -> n.equalsIgnoreCase(p.getName()));
    }

    private void usage(CommandSender sender) {
        sender.sendMessage(Component.text(
                "/dragonhearts give <dragon_heart|fragment|innocent_heart> [player] [amount] | reload | realm | reset [player]",
                NamedTextColor.GRAY));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (!sender.hasPermission("dragonhearts.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            return filter(List.of("give", "reload", "realm", "reset"), args[0]);
        }
        if (args[0].equalsIgnoreCase("give")) {
            if (args.length == 2) {
                return filter(Arrays.stream(ItemManager.Type.values()).map(t -> t.id).toList(), args[1]);
            }
            if (args.length == 3) {
                return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[2]);
            }
        }
        if (args[0].equalsIgnoreCase("reset") && args.length == 2) {
            return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[1]);
        }
        return List.of();
    }

    private List<String> filter(List<String> options, String prefix) {
        String p = prefix.toLowerCase();
        return options.stream().filter(o -> o.toLowerCase().startsWith(p)).toList();
    }
}
