package br.com.wildmc.academy;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.weather.*;
import org.bukkit.event.world.WorldLoadEvent;

final class AcademyLobbyProtection implements Listener {
  private final WildAcademy plugin;

  AcademyLobbyProtection(WildAcademy plugin) {
    this.plugin = plugin;
    Bukkit.getPluginManager().registerEvents(this, plugin);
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
