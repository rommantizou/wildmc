package br.com.wildmc.platform.entity;

import java.util.*;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

abstract class Visual implements AutoCloseable {
  final SharedEntities platform;
  final JavaPlugin owner;
  final Location anchor;
  final Set<UUID> viewers = new HashSet<>();
  boolean closed;

  Visual(SharedEntities platform, JavaPlugin owner, Location anchor) {
    if (anchor == null || anchor.getWorld() == null)
      throw new IllegalArgumentException("Mundo indisponível.");
    this.platform = platform;
    this.owner = owner;
    this.anchor = anchor.clone();
  }

  public final Location location() {
    return anchor.clone();
  }

  final void sync(Player player) {
    boolean near =
        !closed
            && owner.isEnabled()
            && platform.ready(player)
            && player.getWorld().equals(anchor.getWorld())
            && player.getLocation().distanceSquared(anchor) <= 4096
            && anchor.getWorld().isChunkLoaded(anchor.getBlockX() >> 4, anchor.getBlockZ() >> 4);
    if (near) {
      int distance = org.bukkit.Bukkit.getViewDistance();
      Location at = player.getLocation();
      near =
          Math.abs((at.getBlockX() >> 4) - (anchor.getBlockX() >> 4)) <= distance
              && Math.abs((at.getBlockZ() >> 4) - (anchor.getBlockZ() >> 4)) <= distance;
    }
    if (!near) forget(player);
    else if (viewers.add(player.getUniqueId())) showNow(player);
    else maintain(player);
  }

  final void forget(Player player) {
    if (viewers.remove(player.getUniqueId())) hideNow(player);
  }

  final void broadcast(java.util.function.Consumer<Player> action) {
    for (UUID id : new ArrayList<>(viewers)) {
      Player player = org.bukkit.Bukkit.getPlayer(id);
      if (player != null && player.isOnline()) action.accept(player);
    }
  }

  abstract void showNow(Player player);

  abstract void hideNow(Player player);

  void maintain(Player player) {}

  @Override
  public void close() {
    if (closed) return;
    closed = true;
    for (Player player : org.bukkit.Bukkit.getOnlinePlayers()) forget(player);
    viewers.clear();
    platform.remove(this);
  }
}
