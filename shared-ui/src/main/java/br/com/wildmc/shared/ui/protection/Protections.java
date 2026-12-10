package br.com.wildmc.shared.ui.protection;

import br.com.wildmc.shared.ui.hotbar.InventoryReordering;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.event.weather.*;
import org.bukkit.event.world.WorldLoadEvent;

public final class Protections implements Listener, CommandExecutor {
  private final org.bukkit.plugin.java.JavaPlugin plugin;
  private final Set<UUID> builders = new HashSet<>();
  private java.util.function.Predicate<World> applies = world -> true;

  public void excludeWorlds(java.util.function.Predicate<World> excluded) {
    applies = excluded.negate();
  }

  private final java.util.function.Supplier<Location> spawn;
  private final String buildPermission;

  public Protections(
      org.bukkit.plugin.java.JavaPlugin plugin,
      java.util.function.Supplier<Location> spawn,
      String buildPermission) {
    this.plugin = plugin;
    this.spawn = spawn;
    this.buildPermission = buildPermission;
  }

  private boolean enabled(String key) {
    return plugin.getConfig().getBoolean("protections." + key, true);
  }

  private boolean building(Player player) {
    return builders.contains(player.getUniqueId()) && player.hasPermission(buildPermission);
  }

  public void start() {
    for (World world : Bukkit.getWorlds()) environment(world);
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              for (World world : Bukkit.getWorlds()) environment(world);
              for (Player player : Bukkit.getOnlinePlayers()) {
                if (!applies.test(player.getWorld())) continue;
                if (enabled("hunger")) {
                  player.setFoodLevel(20);
                  player.setSaturation(20);
                }
                if (enabled("void")
                    && player.getLocation().getY() < plugin.getConfig().getDouble("void-y", 0)) {
                  Location spawn = this.spawn.get();
                  if (spawn == null) spawn = player.getWorld().getSpawnLocation();
                  player.setFallDistance(0);
                  player.teleport(spawn);
                }
              }
            },
            1L,
            10L);
  }

  private void environment(World world) {
    if (enabled("weather")) {
      if (world.hasStorm()) world.setStorm(false);
      if (world.isThundering()) world.setThundering(false);
    }
    if (enabled("day")) world.setTime(6000);
  }

  @EventHandler
  public void world(WorldLoadEvent e) {
    environment(e.getWorld());
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void damage(EntityDamageEvent e) {
    if (!applies.test(e.getEntity().getWorld())) return;
    if (enabled("damage") && e.getEntity() instanceof Player) e.setCancelled(true);
    if (enabled("damage")
        && e instanceof EntityDamageByEntityEvent
        && ((EntityDamageByEntityEvent) e).getDamager() instanceof Player) e.setCancelled(true);
  }

  @EventHandler
  public void hunger(FoodLevelChangeEvent e) {
    if (!applies.test(e.getEntity().getWorld())) return;
    if (enabled("hunger") && e.getEntity() instanceof Player) e.setCancelled(true);
  }

  @EventHandler
  public void mobs(CreatureSpawnEvent e) {
    if (!applies.test(e.getLocation().getWorld())) return;
    if (enabled("natural-mobs") && !(e.getEntity() instanceof org.bukkit.entity.ArmorStand))
      e.setCancelled(true);
  }

  @EventHandler
  public void blockBreak(BlockBreakEvent e) {
    if (!applies.test(e.getBlock().getWorld())) return;
    if (enabled("blocks") && !building(e.getPlayer())) e.setCancelled(true);
  }

  @EventHandler
  public void blockPlace(BlockPlaceEvent e) {
    if (!applies.test(e.getBlock().getWorld())) return;
    if (enabled("blocks") && !building(e.getPlayer())) e.setCancelled(true);
  }

  @EventHandler
  public void bucketEmpty(PlayerBucketEmptyEvent e) {
    if (!applies.test(e.getPlayer().getWorld())) return;
    if (enabled("blocks") && !building(e.getPlayer())) e.setCancelled(true);
  }

  @EventHandler
  public void bucketFill(PlayerBucketFillEvent e) {
    if (!applies.test(e.getPlayer().getWorld())) return;
    if (enabled("blocks") && !building(e.getPlayer())) e.setCancelled(true);
  }

  @EventHandler
  public void drop(PlayerDropItemEvent e) {
    if (!applies.test(e.getPlayer().getWorld())) return;
    if (enabled("items") && !building(e.getPlayer())) e.setCancelled(true);
  }

  @EventHandler
  public void pickup(PlayerPickupItemEvent e) {
    if (!applies.test(e.getPlayer().getWorld())) return;
    if (enabled("items") && !building(e.getPlayer())) e.setCancelled(true);
  }

  @EventHandler
  public void click(InventoryClickEvent e) {
    if (!applies.test(e.getWhoClicked().getWorld())) return;
    if (enabled("inventory")
        && !InventoryReordering.allows(e)
        && e.getWhoClicked() instanceof Player
        && !building((Player) e.getWhoClicked())) e.setCancelled(true);
  }

  @EventHandler
  public void drag(InventoryDragEvent e) {
    if (!applies.test(e.getWhoClicked().getWorld())) return;
    if (enabled("inventory")
        && !InventoryReordering.allows(e)
        && e.getWhoClicked() instanceof Player
        && !building((Player) e.getWhoClicked())) e.setCancelled(true);
  }

  @EventHandler
  public void interact(PlayerInteractEvent e) {
    if (!applies.test(e.getPlayer().getWorld())) return;
    if (enabled("interactions") && !building(e.getPlayer())) {
      e.setUseInteractedBlock(Event.Result.DENY);
      e.setUseItemInHand(Event.Result.DENY);
    }
  }

  @EventHandler
  public void entityInteract(PlayerInteractEntityEvent e) {
    if (!applies.test(e.getPlayer().getWorld())) return;
    if (enabled("interactions")
        && !building(e.getPlayer())
        && (e.getRightClicked() instanceof org.bukkit.entity.ItemFrame
            || e.getRightClicked() instanceof org.bukkit.entity.ArmorStand)) e.setCancelled(true);
  }

  @EventHandler
  public void weather(WeatherChangeEvent e) {
    if (enabled("weather") && e.toWeatherState()) e.setCancelled(true);
  }

  @EventHandler
  public void thunder(ThunderChangeEvent e) {
    if (enabled("weather") && e.toThunderState()) e.setCancelled(true);
  }

  @EventHandler
  public void explosion(EntityExplodeEvent e) {
    if (enabled("explosions")) {
      e.blockList().clear();
      e.setCancelled(true);
    }
  }

  @EventHandler
  public void blockExplosion(BlockExplodeEvent e) {
    if (enabled("explosions")) {
      e.blockList().clear();
      e.setCancelled(true);
    }
  }

  @EventHandler
  public void ignite(BlockIgniteEvent e) {
    if (enabled("fire")) e.setCancelled(true);
  }

  @EventHandler
  public void burn(BlockBurnEvent e) {
    if (enabled("fire")) e.setCancelled(true);
  }

  @EventHandler
  public void respawn(PlayerRespawnEvent e) {
    if (!applies.test(e.getPlayer().getWorld())) return;
    if (enabled("respawn")) {
      Location spawn = this.spawn.get();
      if (spawn != null) e.setRespawnLocation(spawn);
    }
  }

  @EventHandler
  public void quit(PlayerQuitEvent e) {
    builders.remove(e.getPlayer().getUniqueId());
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player)) {
      sender.sendMessage("Use dentro do jogo.");
      return true;
    }
    if (!sender.hasPermission(buildPermission)) {
      sender.sendMessage("§cSem permissao.");
      return true;
    }
    Player player = (Player) sender;
    if (!builders.remove(player.getUniqueId())) {
      builders.add(player.getUniqueId());
      player.sendMessage("§aModo construcao ativado.");
    } else player.sendMessage("§eModo construcao desativado.");
    return true;
  }
}
