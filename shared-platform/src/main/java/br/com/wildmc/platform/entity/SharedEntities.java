package br.com.wildmc.platform.entity;

import java.util.*;
import java.util.function.*;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.world.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public final class SharedEntities implements Listener, AutoCloseable {
  private final JavaPlugin host;
  final InteractionRouter interactions;
  private final Set<Visual> visuals = new LinkedHashSet<>();
  private final Map<UUID, Object> transitions = new HashMap<>();
  private boolean syncQueued;

  public SharedEntities(JavaPlugin host) {
    this.host = host;
    interactions = new InteractionRouter(host);
    Bukkit.getPluginManager().registerEvents(this, host);
    Bukkit.getScheduler()
        .runTaskTimer(
            host,
            () -> {
              for (Player player : Bukkit.getOnlinePlayers())
                for (Visual visual : new ArrayList<>(visuals)) visual.sync(player);
            },
            1L,
            20L);
  }

  public Hologram hologram(
      JavaPlugin owner, Location anchor, List<TextLine> lines, BiConsumer<Player, Integer> action) {
    Hologram hologram = new Hologram(this, owner, anchor, lines, action);
    add(hologram);
    return hologram;
  }

  public PlayerNpc npc(
      JavaPlugin owner,
      UUID profileId,
      String profileName,
      String hiddenTeam,
      Location anchor,
      String texture,
      String signature,
      ItemStack hand,
      List<TextLine> lines,
      Consumer<Player> action) {
    PlayerNpc npc =
        new PlayerNpc(
            this,
            owner,
            profileId,
            profileName,
            hiddenTeam,
            anchor,
            texture,
            signature,
            hand,
            lines,
            action);
    add(npc);
    return npc;
  }

  private void add(Visual visual) {
    visuals.add(visual);
    for (Player player : Bukkit.getOnlinePlayers()) visual.sync(player);
  }

  void remove(Visual visual) {
    visuals.remove(visual);
  }

  boolean ready(Player player) {
    return player.isOnline() && !transitions.containsKey(player.getUniqueId());
  }

  private void reset(Player player) {
    Object token = new Object();
    transitions.put(player.getUniqueId(), token);
    for (Visual visual : new ArrayList<>(visuals)) visual.forget(player);
    Bukkit.getScheduler()
        .runTaskLater(
            host,
            () -> {
              if (!player.isOnline() || !transitions.remove(player.getUniqueId(), token)) return;
              for (Visual visual : new ArrayList<>(visuals)) visual.sync(player);
            },
            10L);
  }

  @EventHandler
  public void join(PlayerJoinEvent event) {
    reset(event.getPlayer());
  }

  @EventHandler
  public void respawn(PlayerRespawnEvent event) {
    reset(event.getPlayer());
  }

  @EventHandler
  public void world(PlayerChangedWorldEvent event) {
    reset(event.getPlayer());
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    transitions.remove(event.getPlayer().getUniqueId());
    for (Visual visual : new ArrayList<>(visuals)) visual.forget(event.getPlayer());
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void teleport(PlayerTeleportEvent event) {
    Bukkit.getScheduler()
        .runTask(
            host,
            () -> {
              if (!event.getPlayer().isOnline()) return;
              for (Visual visual : new ArrayList<>(visuals)) visual.sync(event.getPlayer());
            });
  }

  private void invalidate(org.bukkit.Chunk chunk) {
    for (Visual visual : new ArrayList<>(visuals)) {
      Location at = visual.anchor;
      if (at.getWorld().equals(chunk.getWorld())
          && (at.getBlockX() >> 4) == chunk.getX()
          && (at.getBlockZ() >> 4) == chunk.getZ())
        for (Player player : Bukkit.getOnlinePlayers()) visual.forget(player);
    }
  }

  private void queueSync() {
    if (syncQueued) return;
    syncQueued = true;
    Bukkit.getScheduler()
        .runTask(
            host,
            () -> {
              syncQueued = false;
              List<Visual> current = new ArrayList<>(visuals);
              for (Player player : Bukkit.getOnlinePlayers())
                for (Visual visual : current) visual.sync(player);
            });
  }

  @EventHandler
  public void chunkLoad(ChunkLoadEvent event) {
    invalidate(event.getChunk());
    queueSync();
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void chunkUnload(ChunkUnloadEvent event) {
    invalidate(event.getChunk());
  }

  @EventHandler
  public void disable(PluginDisableEvent event) {
    for (Visual visual : new ArrayList<>(visuals))
      if (visual.owner == event.getPlugin()) visual.close();
    if (event.getPlugin() instanceof JavaPlugin)
      interactions.remove((JavaPlugin) event.getPlugin());
  }

  @Override
  public void close() {
    for (Visual visual : new ArrayList<>(visuals)) visual.close();
    interactions.close();
    transitions.clear();
  }
}
