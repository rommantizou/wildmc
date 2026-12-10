package br.com.wildmc.core.service.tag;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PlayerSuffixService {
  private final Map<UUID, Map<String, String>> suffixes = new ConcurrentHashMap<>();

  public String get(UUID player) {
    Map<String, String> values = suffixes.getOrDefault(player, java.util.Collections.emptyMap());
    String rank = values.getOrDefault("rank", ""), clan = values.getOrDefault("clan", "");
    if (!rank.isEmpty() && clan.startsWith(" ")) clan = clan.substring(1);
    return values.getOrDefault("legacy", "") + rank + clan;
  }

  public String chat(UUID player) {
    Map<String, String> values = suffixes.getOrDefault(player, java.util.Collections.emptyMap());
    return values.getOrDefault("legacy", "") + values.getOrDefault("rank", "");
  }

  public void set(UUID player, String suffix) {
    set(player, "legacy", suffix);
  }

  public void set(UUID player, String channel, String suffix) {
    Map<String, String> values = suffixes.computeIfAbsent(player, ignored -> new ConcurrentHashMap<>());
    if (suffix == null || suffix.isEmpty()) values.remove(channel); else values.put(channel, suffix);
  }

  public void clear(UUID player) {
    suffixes.remove(player);
  }
}
