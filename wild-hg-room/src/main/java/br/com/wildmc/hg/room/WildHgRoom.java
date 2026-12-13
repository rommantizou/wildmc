package br.com.wildmc.hg.room;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.hg.room.crafting.SoupRecipes;
import br.com.wildmc.hg.room.hotbar.RoomHotbar;
import br.com.wildmc.hg.room.match.MatchState;
import br.com.wildmc.hg.room.match.RoomMatch;
import br.com.wildmc.shared.ui.hotbar.InventoryReordering;
import br.com.wildmc.platform.network.HgRoomDirectory;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.event.weather.*;
import org.bukkit.plugin.java.JavaPlugin;

public final class WildHgRoom extends JavaPlugin implements Listener, CommandExecutor {
  private HgRoomDirectory directory;
  private final AtomicBoolean publishing = new AtomicBoolean();
  private Location spawn;
  private RoomMatch match;
  private br.com.wildmc.hg.room.world.ArenaTemplate arenaTemplate;
  private br.com.wildmc.hg.room.world.MapRotation maps;
  private br.com.wildmc.hg.room.match.RoundReturn roundReturn;
  private br.com.wildmc.shared.ui.hg.leaderboard.HgLeaderboards leaderboards;
  private br.com.wildmc.shared.ui.hg.podium.HgPodium podium;
  private boolean open;
  private volatile long lastPublished;
  private int id, capacity;
  private String server;
  private br.com.wildmc.hg.room.scoreboard.RoomScoreboard scoreboard;
  private br.com.wildmc.shared.ui.rank.ModeRanks ranks;
  private final java.util.Set<java.util.UUID> previews = new java.util.HashSet<>();

  @Override
  public void onEnable() {
    saveDefaultConfig();
    try {
      WildCorePlugin core = (WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core");
      directory = new HgRoomDirectory(() -> core.database().openConnection());
      id = getConfig().getInt("room-id", 1);
      capacity = getConfig().getInt("capacity", 80);
      server = getConfig().getString("server-name", "hg-room-1");
      if (id < 1 || capacity < 1 || capacity > 200 || !server.matches("hg-room-[1-9][0-9]*"))
        throw new IOException("ID, capacidade ou destino inválido");
      Bukkit.getPluginManager().registerEvents(this, this);
      SoupRecipes.register();
      match = new RoomMatch(this, () -> spawn, this::heartbeat);
      maps = br.com.wildmc.hg.room.world.MapRotation.prepared(
          getConfig().getString("terrain.world", "hg-arena"),
          getConfig().getStringList("maps.list"), getConfig().getInt("maps.current", 0));
      arenaTemplate = selectedTemplate();
      roundReturn =
          new br.com.wildmc.hg.room.match.RoundReturn(
              this,
              core.services().get(br.com.wildmc.core.service.data.PlayerDataService.class),
              this::resetArena);
      match.onFinished(roundReturn::finish);
      Bukkit.getPluginManager().registerEvents(match, this);
      Bukkit.getPluginManager()
          .registerEvents(new br.com.wildmc.shared.ui.combat.SoupHealing(match::playing), this);
      getCommand("whg").setExecutor(match);
      getCommand("whg").setTabCompleter(match);
      scoreboard = new br.com.wildmc.hg.room.scoreboard.RoomScoreboard(this, id, capacity, match);
      scoreboard.start();
      ranks = new br.com.wildmc.shared.ui.rank.ModeRanks(this,
          br.com.wildmc.core.service.rank.RankRepository.Mode.HG);
      getCommand("whgroom").setExecutor(this);
      Bukkit.getMessenger().registerOutgoingPluginChannel(this, "wild:connect");
      getCommand("lobby").setExecutor(
          new br.com.wildmc.shared.ui.spawn.LobbyCommand(
              player -> {
                try {
                  ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                  new DataOutputStream(bytes)
                      .writeUTF(getConfig().getString("return-server", "hg"));
                  player.sendPluginMessage(this, "wild:connect", bytes.toByteArray());
                } catch (IOException error) {
                  player.sendMessage("§cNão foi possível retornar ao lobby HG.");
                }
              }));
      Bukkit.getScheduler().runTaskTimer(this, this::heartbeat, 1L, 20L);
      completeWorldOperation(arenaTemplate.restore());
    } catch (Exception error) {
      getLogger().log(java.util.logging.Level.SEVERE, "Falha ao preparar sala de HG", error);
      Bukkit.shutdown();
    }
  }

  private br.com.wildmc.hg.room.world.ArenaTemplate selectedTemplate() throws IOException {
    File source = new File(new File(getDataFolder(), "maps"), maps.mapName());
    return new br.com.wildmc.hg.room.world.ArenaTemplate(this, maps.worldName(), source.toPath());
  }

  private void prepareArena() {
    try {
      WaitingStructure.prepare(
          this,
          maps.worldName(),
          (location, layout) -> {
            spawn = location;
            if (getConfig().isConfigurationSection("waiting-spawn")) {
              Location saved =
                  new Location(
                      location.getWorld(),
                      getConfig().getDouble("waiting-spawn.x"),
                      getConfig().getDouble("waiting-spawn.y"),
                      getConfig().getDouble("waiting-spawn.z"),
                      (float) getConfig().getDouble("waiting-spawn.yaw"),
                      (float) getConfig().getDouble("waiting-spawn.pitch"));
              if (saved.getY() >= getConfig().getInt("waiting-base-y", 180)
                  && saved.getY() < 254
                  && Math.abs(saved.getX()) < 1000
                  && Math.abs(saved.getZ()) < 1000) spawn = saved;
            }
            spawn
                .getWorld()
                .setSpawnLocation(spawn.getBlockX(), spawn.getBlockY(), spawn.getBlockZ());
            remapWaitingDisplays();
            podium = new br.com.wildmc.shared.ui.hg.podium.HgPodium(this);
            new br.com.wildmc.hg.room.ranking.RoomPodiumCommand(this, podium);
            leaderboards = new br.com.wildmc.shared.ui.hg.leaderboard.HgLeaderboards(this, podium);
            leaderboards.start();
            match.onStatsSaved(leaderboards::refreshNow);
            match.reset();
            match.prepareColiseum(location.getWorld(), layout);
            roundReturn.ready();
            open = true;
            heartbeat();
            getLogger().info("HG #" + id + " aguardando jogadores. Mapa "
                + (maps.index() + 1) + "/" + maps.count() + ": " + maps.worldName()
                + " (mapa pronto: " + maps.mapName() + ")");
          });
    } catch (Exception error) {
      failReset(error);
    }
  }

  private void resetArena() {
    open = false;
    org.bukkit.World world = spawn == null ? null : spawn.getWorld();
    spawn = null;
    if (leaderboards != null) {
      leaderboards.close();
      leaderboards = null;
    }
    if (podium != null) {
      podium.close();
      podium = null;
    }
    match.close();
    previews.clear();
    heartbeat();
    if (world == null || !world.getPlayers().isEmpty() || !Bukkit.unloadWorld(world, false)) {
      failReset(new IOException("Mundo ainda ocupado ou não pôde ser descarregado"));
      return;
    }
    try {
      arenaTemplate.close();
      maps.next();
      getConfig().set("maps.current", maps.index());
      saveConfig();
      arenaTemplate = selectedTemplate();
      completeWorldOperation(arenaTemplate.restore());
    } catch (Exception error) {
      failReset(error);
    }
  }

  private void remapWaitingDisplays() {
    boolean changed = false;
    for (String section : new String[] {"npcs", "hg-leaderboards"}) {
      org.bukkit.configuration.ConfigurationSection entries = getConfig().getConfigurationSection(section);
      if (entries == null) continue;
      for (String key : entries.getKeys(false)) {
        String path = section + "." + key + ".world";
        String previous = getConfig().getString(path);
        if (maps.ownsWorld(previous) && !maps.worldName().equals(previous)) {
          getConfig().set(path, maps.worldName());
          changed = true;
        }
      }
    }
    if (changed) saveConfig();
  }

  private void completeWorldOperation(java.util.concurrent.CompletableFuture<Void> operation) {
    operation.whenComplete(
        (ignored, error) -> {
          if (isEnabled())
            Bukkit.getScheduler()
                .runTask(
                    this,
                    () -> {
                      if (error != null) failReset(error);
                      else prepareArena();
                    });
        });
  }

  private void failReset(Throwable error) {
    open = false;
    getLogger()
        .log(
            java.util.logging.Level.SEVERE,
            "Sala fechada: falha ao preparar o mapa original",
            error);
  }

  private boolean available() {
    return open
        && match.phase() == MatchState.Phase.WAITING
        && spawn != null
        && System.currentTimeMillis() - lastPublished < 10000;
  }

  private void heartbeat() {
    for (Player player : Bukkit.getOnlinePlayers()) {
      if (match.phase() != MatchState.Phase.WAITING) continue;
      player.setFoodLevel(20);
      player.setSaturation(20);
      player.setFireTicks(0);
      if (spawn != null) {
        boolean preview = previews.contains(player.getUniqueId());
        double limit = preview ? 0 : getConfig().getInt("waiting-base-y", 180) - 8;
        if (player.getLocation().getY() < limit) player.teleport(spawn);
      }
    }
    if (!publishing.compareAndSet(false, true)) return;
    int count = Bukkit.getOnlinePlayers().size();
    String state =
        spawn == null
            ? "PREPARING"
            : match.phase() != MatchState.Phase.WAITING
                ? match.phase().name()
                : open ? "WAITING" : "CLOSED";
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            this,
            () -> {
              try {
                directory.initialize();
                directory.publish(id, server, state, count, capacity);
                lastPublished = System.currentTimeMillis();
              } catch (Exception error) {
                lastPublished = 0;
              } finally {
                publishing.set(false);
              }
            });
  }

  @Override
  public void onDisable() {
    if (ranks != null) ranks.close();
    open = false;
    if (scoreboard != null) scoreboard.close();
    if (roundReturn != null) roundReturn.close();
    if (match != null) match.close();
    if (arenaTemplate != null) arenaTemplate.close();
    if (leaderboards != null) leaderboards.close();
    if (podium != null) podium.close();
  }

  @EventHandler
  public void login(PlayerLoginEvent event) {
    if (!available())
      event.disallow(
          PlayerLoginEvent.Result.KICK_OTHER, "§cEssa sala de HG ainda não está disponível.");
    else if (Bukkit.getOnlinePlayers().size() >= capacity)
      event.disallow(PlayerLoginEvent.Result.KICK_FULL, "§cEssa sala de HG está lotada.");
  }

  @EventHandler
  public void join(PlayerJoinEvent event) {
    event.setJoinMessage(null);
    Player player = event.getPlayer();
    player.getInventory().clear();
    player.getInventory().setArmorContents(null);
    player.setGameMode(GameMode.ADVENTURE);
    player.setAllowFlight(false);
    player.setHealth(player.getMaxHealth());
    player.teleport(spawn);
    RoomHotbar.give(player);
    player.sendMessage("§aHG #" + id + " §7» §fAguardando por jogadores...");
    heartbeat();
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    event.setQuitMessage(null);
    previews.remove(event.getPlayer().getUniqueId());
  }

  @EventHandler
  public void respawn(PlayerRespawnEvent event) {
    if (spawn != null) event.setRespawnLocation(spawn);
  }

  @EventHandler
  public void use(PlayerInteractEvent event) {
    if (!match.playing(event.getPlayer())) event.setCancelled(true);
  }

  @EventHandler
  public void damage(EntityDamageEvent event) {
    match.damage(event);
  }

  @EventHandler
  public void food(FoodLevelChangeEvent event) {
    if (!(event.getEntity() instanceof Player) || !match.playing((Player) event.getEntity()))
      event.setCancelled(true);
  }

  @EventHandler
  public void mob(CreatureSpawnEvent event) {
    boolean terrain =
        event
                .getLocation()
                .getWorld()
                .getName()
                .equals(maps == null ? "" : maps.worldName())
            && event.getLocation().getY() < getConfig().getInt("waiting-base-y", 180) - 8;
    if (!terrain || !(event.getEntity() instanceof org.bukkit.entity.Animals))
      event.setCancelled(true);
  }

  @EventHandler
  public void breakBlock(BlockBreakEvent event) {
    if (!match.playing(event.getPlayer())) event.setCancelled(true);
  }

  @EventHandler
  public void placeBlock(BlockPlaceEvent event) {
    if (!match.playing(event.getPlayer())) event.setCancelled(true);
  }

  @EventHandler
  public void drop(PlayerDropItemEvent event) {
    if (!match.playing(event.getPlayer())) event.setCancelled(true);
  }

  @EventHandler
  public void pickup(PlayerPickupItemEvent event) {
    if (!match.playing(event.getPlayer())) event.setCancelled(true);
  }

  @EventHandler
  public void click(InventoryClickEvent event) {
    if (!match.playing((Player) event.getWhoClicked()) && !InventoryReordering.allows(event))
      event.setCancelled(true);
  }

  @EventHandler
  public void drag(InventoryDragEvent event) {
    if (!match.playing((Player) event.getWhoClicked()) && !InventoryReordering.allows(event))
      event.setCancelled(true);
  }

  @EventHandler
  public void rain(WeatherChangeEvent event) {
    if (event.toWeatherState()) event.setCancelled(true);
  }

  @EventHandler
  public void thunder(ThunderChangeEvent event) {
    if (event.toThunderState()) event.setCancelled(true);
  }

  @EventHandler
  public void explosion(EntityExplodeEvent event) {
    event.setCancelled(true);
  }

  @EventHandler
  public void burn(BlockBurnEvent event) {
    event.setCancelled(true);
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!sender.hasPermission("wild.hg.room.admin")) {
      sender.sendMessage("§cEsse comando não existe.");
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("maps")) {
      sender.sendMessage("§aMapa " + (maps.index() + 1) + "/" + maps.count()
          + " §7» §f" + maps.mapName());
      sender.sendMessage("§7A sala troca de mapa automaticamente após cada partida.");
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("nextmap")) {
      if (spawn == null || match.phase() != MatchState.Phase.WAITING
          || !Bukkit.getOnlinePlayers().isEmpty()) {
        sender.sendMessage("§cTroque o mapa pelo console, com a sala vazia e aguardando.");
        return true;
      }
      sender.sendMessage("§ePreparando o próximo mapa da rotação...");
      resetArena();
      return true;
    }
    if (args.length == 1
        && sender instanceof Player
        && spawn != null
        && (args[0].equalsIgnoreCase("terrain") || args[0].equalsIgnoreCase("waiting"))) {
      Player player = (Player) sender;
      if (args[0].equalsIgnoreCase("waiting")) {
        previews.remove(player.getUniqueId());
        player.setAllowFlight(false);
        player.teleport(spawn);
      } else {
        previews.add(player.getUniqueId());
        org.bukkit.World world = spawn.getWorld();
        int x = 50, z = 0;
        int top = Math.min(150, getConfig().getInt("match.spawn-max-y", 150));
        while (top > 1 && !world.getBlockAt(x, top, z).getType().isSolid()) top--;
        player.teleport(new Location(world, x + .5, top + 3, z + .5));
        player.setAllowFlight(true);
        player.setFlying(true);
      }
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("setspawn") && sender instanceof Player) {
      Player player = (Player) sender;
      if (spawn == null || !player.getWorld().equals(spawn.getWorld())) {
        sender.sendMessage("§cEntre no mundo de espera.");
        return true;
      }
      spawn = player.getLocation().clone();
      getConfig().set("waiting-spawn.x", spawn.getX());
      getConfig().set("waiting-spawn.y", spawn.getY());
      getConfig().set("waiting-spawn.z", spawn.getZ());
      getConfig().set("waiting-spawn.yaw", spawn.getYaw());
      getConfig().set("waiting-spawn.pitch", spawn.getPitch());
      saveConfig();
      sender.sendMessage("§aSpawn da espera definido.");
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("close")) {
      open = false;
      heartbeat();
      sender.sendMessage("§eSala fechada para novas entradas.");
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("open") && spawn != null) {
      open = true;
      heartbeat();
      sender.sendMessage("§aSala aberta.");
      return true;
    }
    sender.sendMessage("§e/whgroom <setspawn|open|close|terrain|waiting|maps|nextmap>");
    return true;
  }
}
