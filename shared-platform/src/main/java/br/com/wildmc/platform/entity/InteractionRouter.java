package br.com.wildmc.platform.entity;

import io.netty.channel.Channel;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;

final class InteractionRouter implements Listener, AutoCloseable {
  private static final String HANDLER = "wild_entities";
  private final JavaPlugin host;
  private final Map<Integer, Consumer<Player>> targets = new ConcurrentHashMap<>();
  private final Set<Hologram> texts = new LinkedHashSet<>();
  private final Map<UUID, AtomicLong> submitted = new ConcurrentHashMap<>();
  private final Map<JavaPlugin, Map<String, Map<UUID, Long>>> cooldowns = new HashMap<>();

  InteractionRouter(JavaPlugin host) {
    this.host = host;
    Bukkit.getPluginManager().registerEvents(this, host);
    for (Player player : Bukkit.getOnlinePlayers()) install(player);
  }

  void register(int id, Consumer<Player> action) {
    targets.put(id, action);
  }

  void remove(int id) {
    targets.remove(id);
  }

  void register(Hologram text) {
    texts.add(text);
  }

  void remove(Hologram text) {
    texts.remove(text);
  }

  void remove(JavaPlugin owner) {
    cooldowns.remove(owner);
  }

  boolean allow(JavaPlugin owner, String group, Player player, long interval) {
    Map<UUID, Long> times =
        cooldowns
            .computeIfAbsent(owner, ignored -> new HashMap<>())
            .computeIfAbsent(group, ignored -> new HashMap<>());
    long now = System.nanoTime();
    Long previous = times.get(player.getUniqueId());
    if (previous != null && now - previous < interval * 1000000L) return false;
    times.put(player.getUniqueId(), now);
    return true;
  }

  private void install(Player player) {
    Channel channel = ((CraftPlayer) player).getHandle().playerConnection.networkManager.channel;
    channel
        .eventLoop()
        .execute(
            () -> {
              if (!channel.isActive() || channel.pipeline().get("packet_handler") == null) return;
              if (channel.pipeline().get(HANDLER) != null) channel.pipeline().remove(HANDLER);
              channel
                  .pipeline()
                  .addBefore(
                      "packet_handler",
                      HANDLER,
                      new EntityPacketHandler(
                          targets::containsKey,
                          id -> {
                            Consumer<Player> action = targets.get(id);
                            if (action == null || !host.isEnabled()) return;
                            AtomicLong time =
                                submitted.computeIfAbsent(
                                    player.getUniqueId(), ignored -> new AtomicLong());
                            long now = System.nanoTime(), previous = time.get();
                            if ((previous != 0 && now - previous < 25000000L)
                                || !time.compareAndSet(previous, now)) return;
                            Bukkit.getScheduler()
                                .runTask(
                                    host,
                                    () -> {
                                      if (player.isOnline() && targets.get(id) == action)
                                        action.accept(player);
                                    });
                          }));
            });
  }

  private void uninstall(Player player) {
    Channel channel = ((CraftPlayer) player).getHandle().playerConnection.networkManager.channel;
    channel
        .eventLoop()
        .execute(
            () -> {
              if (channel.pipeline().get(HANDLER) != null) channel.pipeline().remove(HANDLER);
            });
    submitted.remove(player.getUniqueId());
    for (Map<String, Map<UUID, Long>> groups : cooldowns.values())
      for (Map<UUID, Long> times : groups.values()) times.remove(player.getUniqueId());
  }

  void clickText(Player player) {
    Hologram nearest = null;
    Hologram.Hit hit = null;
    for (Hologram text : texts) {
      Hologram.Hit candidate = text.intersect(player);
      if (candidate != null && (hit == null || candidate.distance < hit.distance)) {
        nearest = text;
        hit = candidate;
      }
    }
    if (nearest != null) nearest.click(player, hit.line);
  }

  private boolean hasText(Player player) {
    for (Hologram text : texts) if (text.intersect(player) != null) return true;
    return false;
  }

  @EventHandler(priority = EventPriority.LOWEST)
  public void interact(PlayerInteractEvent event) {
    switch (event.getAction()) {
      case LEFT_CLICK_AIR:
      case LEFT_CLICK_BLOCK:
      case RIGHT_CLICK_AIR:
      case RIGHT_CLICK_BLOCK:
        if (hasText(event.getPlayer())) {
          clickText(event.getPlayer());
          event.setCancelled(true);
        }
        break;
      default:
        break;
    }
  }

  @EventHandler(priority = EventPriority.LOWEST)
  public void swing(PlayerAnimationEvent event) {
    if (hasText(event.getPlayer())) {
      clickText(event.getPlayer());
      event.setCancelled(true);
    }
  }

  @EventHandler
  public void join(PlayerJoinEvent event) {
    install(event.getPlayer());
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    uninstall(event.getPlayer());
  }

  @Override
  public void close() {
    for (Player player : Bukkit.getOnlinePlayers()) uninstall(player);
    targets.clear();
    texts.clear();
    cooldowns.clear();
    submitted.clear();
  }
}
