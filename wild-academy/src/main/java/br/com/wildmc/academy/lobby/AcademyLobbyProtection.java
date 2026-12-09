package br.com.wildmc.academy.lobby;

import br.com.wildmc.academy.WildAcademy;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.weather.*;
import org.bukkit.event.world.WorldLoadEvent;

public final class AcademyLobbyProtection implements Listener, CommandExecutor {
  private final WildAcademy plugin;
  private final Set<UUID> builders = new HashSet<>();

  public AcademyLobbyProtection(WildAcademy plugin) {
    this.plugin = plugin;
    Bukkit.getPluginManager().registerEvents(this, plugin);
    plugin.getCommand("wbuild").setExecutor(this);
    for (World world : Bukkit.getWorlds()) clear(world);
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              for (World world : Bukkit.getWorlds()) if (lobby(world)) world.setTime(6000);
            },
            20L,
            20L);
  }

  private boolean lobby(World world) {
    return world
        .getName()
        .equals(plugin.getConfig().getString("spawn.world", Bukkit.getWorlds().get(0).getName()));
  }

  private boolean building(Player player) {
    return builders.contains(player.getUniqueId()) && player.hasPermission("wild.academy.build");
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void breakBlock(BlockBreakEvent event) {
    if (lobby(event.getBlock().getWorld()) && !building(event.getPlayer()))
      event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void placeBlock(BlockPlaceEvent event) {
    if (lobby(event.getBlock().getWorld()) && !building(event.getPlayer()))
      event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void emptyBucket(PlayerBucketEmptyEvent event) {
    if (lobby(event.getBlockClicked().getWorld()) && !building(event.getPlayer()))
      event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void fillBucket(PlayerBucketFillEvent event) {
    if (lobby(event.getBlockClicked().getWorld()) && !building(event.getPlayer()))
      event.setCancelled(true);
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    builders.remove(event.getPlayer().getUniqueId());
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player)) {
      sender.sendMessage("Use dentro do jogo.");
      return true;
    }
    if (!sender.hasPermission("wild.academy.build")) {
      sender.sendMessage("§cSem permissão.");
      return true;
    }
    Player player = (Player) sender;
    if (builders.remove(player.getUniqueId())) player.sendMessage("§eModo construção desativado.");
    else {
      builders.add(player.getUniqueId());
      player.sendMessage("§aModo construção ativado.");
    }
    return true;
  }

  private void clear(World world) {
    if (!lobby(world)) return;
    world.setStorm(false);
    world.setThundering(false);
    world.setTime(6000);
    world.setGameRuleValue("doDaylightCycle", "false");
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void damage(EntityDamageEvent event) {
    if (event.getEntity() instanceof Player && lobby(event.getEntity().getWorld())) {
      if (plugin.allowsTrainingDamage(event)) return;
      event.setCancelled(true);
      event.getEntity().setFireTicks(0);
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void weather(WeatherChangeEvent event) {
    if (event.toWeatherState() && lobby(event.getWorld())) event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void thunder(ThunderChangeEvent event) {
    if (event.toThunderState() && lobby(event.getWorld())) event.setCancelled(true);
  }

  @EventHandler
  public void load(WorldLoadEvent event) {
    clear(event.getWorld());
  }
}
