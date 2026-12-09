package br.com.wildmc.core.service.tag;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PlayerSuffixService {
  private final Map<UUID, String> suffixes = new ConcurrentHashMap<>();

  public String get(UUID player) {
    return suffixes.getOrDefault(player, "");
  }

  public void set(UUID player, String suffix) {
    if (suffix == null || suffix.isEmpty()) suffixes.remove(player);
    else suffixes.put(player, suffix);
  }

  public void clear(UUID player) {
    suffixes.remove(player);
  }
}
