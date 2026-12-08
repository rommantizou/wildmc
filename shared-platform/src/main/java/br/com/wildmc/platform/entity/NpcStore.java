package br.com.wildmc.platform.entity;

import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;

public final class NpcStore {
  public static final class Entry {
    public final int id;
    public final String mode;
    private final Location location;

    Entry(int id, String mode, Location location) {
      this.id = id;
      this.mode = mode;
      this.location = location.clone();
    }

    public Location location() {
      return location.clone();
    }
  }

  private final JavaPlugin owner;

  public NpcStore(JavaPlugin owner) {
    this.owner = owner;
  }

  public List<Entry> load(Set<String> modes) {
    List<Entry> entries = new ArrayList<>();
    if (!owner.getConfig().isConfigurationSection("npcs")) return entries;
    for (String key : owner.getConfig().getConfigurationSection("npcs").getKeys(false)) {
      String path = "npcs." + key;
      try {
        int id = Integer.parseInt(key);
        String mode = owner.getConfig().getString(path + ".mode", "");
        World world = Bukkit.getWorld(owner.getConfig().getString(path + ".world", ""));
        if (world == null || !modes.contains(mode)) continue;
        entries.add(
            new Entry(
                id,
                mode,
                new Location(
                    world,
                    owner.getConfig().getDouble(path + ".x"),
                    owner.getConfig().getDouble(path + ".y"),
                    owner.getConfig().getDouble(path + ".z"),
                    (float) owner.getConfig().getDouble(path + ".yaw"),
                    0)));
      } catch (RuntimeException exception) {
        owner.getLogger().warning("NPC inválido: " + key);
      }
    }
    return entries;
  }

  public Entry create(String mode, Location location) {
    int id = Math.max(1, owner.getConfig().getInt("npc-next-id", 1));
    while (owner.getConfig().contains("npcs." + id)) {
      if (id == Integer.MAX_VALUE)
        throw new IllegalStateException("Limite de IDs de NPC atingido.");
      id++;
    }
    if (id == Integer.MAX_VALUE) throw new IllegalStateException("Limite de IDs de NPC atingido.");
    String path = "npcs." + id;
    owner.getConfig().set(path + ".mode", mode);
    owner.getConfig().set(path + ".world", location.getWorld().getName());
    owner.getConfig().set(path + ".x", location.getX());
    owner.getConfig().set(path + ".y", location.getY());
    owner.getConfig().set(path + ".z", location.getZ());
    owner.getConfig().set(path + ".yaw", location.getYaw());
    owner.getConfig().set("npc-next-id", id + 1);
    owner.saveConfig();
    return new Entry(id, mode, location);
  }

  public void remove(int id) {
    owner.getConfig().set("npcs." + id, null);
    owner.saveConfig();
  }
}
