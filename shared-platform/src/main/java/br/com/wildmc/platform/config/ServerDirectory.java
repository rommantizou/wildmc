package br.com.wildmc.platform.config;

import java.util.Objects;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

public final class ServerDirectory {
  private final Supplier<? extends ConfigurationSection> configuration;

  public ServerDirectory(Supplier<? extends ConfigurationSection> configuration) {
    this.configuration = Objects.requireNonNull(configuration, "configuration");
  }

  public String gameServer(String mode) {
    return name("game-servers." + mode, defaultServer(mode));
  }

  public String npcServer(String mode) {
    return name("npc-servers." + mode, defaultServer(mode));
  }

  public String worldName(String mode, String fallback) {
    Object value = configuration.get().get("mode-worlds." + mode);
    return value instanceof String ? ((String) value).trim() : fallback;
  }

  public int players(String mode, String fallback) {
    String name = worldName(mode, fallback);
    World world = name.isEmpty() ? null : Bukkit.getWorld(name);
    return world == null ? 0 : world.getPlayers().size();
  }

  private String name(String path, String fallback) {
    Object value = configuration.get().get(path);
    return value instanceof String && !((String) value).trim().isEmpty()
        ? ((String) value).trim()
        : fallback;
  }

  private static String defaultServer(String mode) {
    return mode.equals("academy") ? "academy-lobby" : mode;
  }
}
