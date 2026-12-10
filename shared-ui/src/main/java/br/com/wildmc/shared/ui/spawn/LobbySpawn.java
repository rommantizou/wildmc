package br.com.wildmc.shared.ui.spawn;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;

public final class LobbySpawn implements Listener, CommandExecutor {
  private final JavaPlugin plugin;
  private final String permission, label;

  public LobbySpawn(JavaPlugin plugin, String permission, String label) {
    this.plugin = plugin;
    this.permission = permission;
    this.label = label;
  }

  public void start() {
    Bukkit.getPluginManager().registerEvents(this, plugin);
    plugin.getCommand("wsetlobby").setExecutor(this);
    LobbyCommand.register(plugin, this::location);
  }

  public Location location() {
    String name = plugin.getConfig().getString("spawn.world");
    World world = name == null ? null : Bukkit.getWorld(name);
    if (world == null) return null;
    return new Location(
        world,
        plugin.getConfig().getDouble("spawn.x"),
        plugin.getConfig().getDouble("spawn.y"),
        plugin.getConfig().getDouble("spawn.z"),
        (float) plugin.getConfig().getDouble("spawn.yaw"),
        (float) plugin.getConfig().getDouble("spawn.pitch"));
  }

  @EventHandler
  public void join(PlayerJoinEvent event) {
    event.setJoinMessage(null);
    Player player = event.getPlayer();
    player.setFoodLevel(20);
    player.setSaturation(20);
    Location at = location();
    if (at != null) player.teleport(at);
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    event.setQuitMessage(null);
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String alias, String[] args) {
    if (!sender.hasPermission(permission)) {
      sender.sendMessage("§cEsse comando não existe.");
      return true;
    }
    if (!(sender instanceof Player)) {
      sender.sendMessage("Use dentro do jogo.");
      return true;
    }
    if (args.length != 0) {
      sender.sendMessage("§cUse /wsetlobby.");
      return true;
    }
    Location at = ((Player) sender).getLocation();
    plugin.getConfig().set("spawn.world", at.getWorld().getName());
    plugin.getConfig().set("spawn.x", at.getX());
    plugin.getConfig().set("spawn.y", at.getY());
    plugin.getConfig().set("spawn.z", at.getZ());
    plugin.getConfig().set("spawn.yaw", at.getYaw());
    plugin.getConfig().set("spawn.pitch", at.getPitch());
    plugin.saveConfig();
    at.getWorld().setSpawnLocation(at.getBlockX(), at.getBlockY(), at.getBlockZ());
    sender.sendMessage("§aSpawn do " + label + " definido!");
    return true;
  }
}
