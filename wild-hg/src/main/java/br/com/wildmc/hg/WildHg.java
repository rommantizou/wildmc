package br.com.wildmc.hg;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.hg.leaderboard.HgLeaderboards;
import br.com.wildmc.hg.npc.HgNpcs;
import br.com.wildmc.hg.podium.HgPodium;
import br.com.wildmc.hg.scoreboard.HgScoreboard;
import br.com.wildmc.shared.ui.flight.FlightCommand;
import br.com.wildmc.shared.ui.hotbar.LobbyHotbar;
import br.com.wildmc.shared.ui.navigation.GameSelector;
import br.com.wildmc.shared.ui.navigation.LobbySelector;
import br.com.wildmc.shared.ui.profile.ProfileMenus;
import br.com.wildmc.shared.ui.protection.Protections;
import br.com.wildmc.shared.ui.visibility.PlayerVisibility;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;

public final class WildHg extends JavaPlugin implements Listener {
  private HgScoreboard scoreboard;
  private HgLeaderboards leaderboards;
  private HgPodium podium;

  @Override
  public void onEnable() {
    saveDefaultConfig();
    org.bukkit.plugin.Plugin core = Bukkit.getPluginManager().getPlugin("wild-core");
    if (!(core instanceof WildCorePlugin) || !core.isEnabled()) {
      Bukkit.getPluginManager().disablePlugin(this);
      return;
    }
    Bukkit.getPluginManager().registerEvents(this, this);
    Protections protections = new Protections(this, this::spawn, "wild.hg.build");
    Bukkit.getPluginManager().registerEvents(protections, this);
    getCommand("wbuild").setExecutor(protections);
    protections.start();
    new LobbyHotbar(this).start();
    new PlayerVisibility(this).start();
    new LobbySelector(this).start();
    new GameSelector(this).start();
    new ProfileMenus(this).start();
    new FlightCommand(this, "wild.hg.fly").start();
    podium = new HgPodium(this);
    new HgNpcs(this, podium).start();
    scoreboard = new HgScoreboard(this);
    scoreboard.start();
    leaderboards = new HgLeaderboards(this, podium);
    leaderboards.start();
  }

  @Override
  public void onDisable() {
    if (leaderboards != null) leaderboards.close();
    if (podium != null) podium.close();
    if (scoreboard != null) scoreboard.close();
  }

  private Location spawn() {
    String name = getConfig().getString("spawn.world");
    World world = name == null ? null : Bukkit.getWorld(name);
    if (world == null) return null;
    return new Location(
        world,
        getConfig().getDouble("spawn.x"),
        getConfig().getDouble("spawn.y"),
        getConfig().getDouble("spawn.z"),
        (float) getConfig().getDouble("spawn.yaw"),
        (float) getConfig().getDouble("spawn.pitch"));
  }

  @EventHandler
  public void join(PlayerJoinEvent event) {
    event.setJoinMessage(null);
    Player player = event.getPlayer();
    player.setFoodLevel(20);
    player.setSaturation(20);
    Location at = spawn();
    if (at != null) player.teleport(at);
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    event.setQuitMessage(null);
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!command.getName().equals("wsetlobby")) return false;
    if (!sender.hasPermission("wild.hg.setspawn")) {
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
    getConfig().set("spawn.world", at.getWorld().getName());
    getConfig().set("spawn.x", at.getX());
    getConfig().set("spawn.y", at.getY());
    getConfig().set("spawn.z", at.getZ());
    getConfig().set("spawn.yaw", at.getYaw());
    getConfig().set("spawn.pitch", at.getPitch());
    saveConfig();
    at.getWorld().setSpawnLocation(at.getBlockX(), at.getBlockY(), at.getBlockZ());
    sender.sendMessage("§aSpawn do HG definido!");
    return true;
  }
}
