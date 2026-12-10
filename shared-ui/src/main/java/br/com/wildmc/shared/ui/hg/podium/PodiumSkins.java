package br.com.wildmc.shared.ui.hg.podium;

import br.com.wildmc.core.service.skin.SkinTexture;
import br.com.wildmc.shared.ui.hg.leaderboard.HgTopPlayer;
import com.google.gson.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

final class PodiumSkins {
  private final JavaPlugin plugin;
  private final File file;
  private final SkinTexture empty;
  private final Map<UUID, Cached> cache = new ConcurrentHashMap<>();

  PodiumSkins(JavaPlugin plugin) {
    this.plugin = plugin;
    file = new File(plugin.getDataFolder(), "podium-skins.yml");
    empty =
        new SkinTexture(
            plugin.getConfig().getString("podium.empty-skin.value"),
            plugin.getConfig().getString("podium.empty-skin.signature"));
    YamlConfiguration saved = YamlConfiguration.loadConfiguration(file);
    for (String key : saved.getKeys(false)) {
      try {
        String value = saved.getString(key + ".value", ""),
            signature = saved.getString(key + ".signature", "");
        if (!value.isEmpty() && !signature.isEmpty())
          cache.put(
              UUID.fromString(key),
              new Cached(new SkinTexture(value, signature), saved.getLong(key + ".updated")));
      } catch (IllegalArgumentException ignored) {
      }
    }
  }

  SkinTexture empty() {
    return empty;
  }

  SkinTexture get(UUID id) {
    Cached skin = cache.get(id);
    return skin == null ? empty : skin.texture;
  }

  void remember(UUID id, SkinTexture texture) {
    cache.put(id, new Cached(texture, System.currentTimeMillis()));
  }

  void resolve(HgTopPlayer player) {
    Cached cached = cache.get(player.id);
    if (cached != null && System.currentTimeMillis() - cached.updated < 600_000) return;
    UUID offline =
        UUID.nameUUIDFromBytes(("OfflinePlayer:" + player.name).getBytes(StandardCharsets.UTF_8));
    if (player.id.equals(offline)) return;
    HttpURLConnection connection = null;
    try {
      connection =
          (HttpURLConnection)
              new URL(
                      "https://sessionserver.mojang.com/session/minecraft/profile/"
                          + player.id.toString().replace("-", "")
                          + "?unsigned=false")
                  .openConnection();
      connection.setConnectTimeout(3000);
      connection.setReadTimeout(3000);
      if (connection.getResponseCode() != 200) return;
      try (Reader reader =
          new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8)) {
        JsonObject profile = new JsonParser().parse(reader).getAsJsonObject();
        for (JsonElement element : profile.getAsJsonArray("properties")) {
          JsonObject property = element.getAsJsonObject();
          if ("textures".equals(property.get("name").getAsString()) && property.has("signature")) {
            SkinTexture fetched =
                new SkinTexture(
                    property.get("value").getAsString(), property.get("signature").getAsString());
            cache.compute(
                player.id,
                (id, current) ->
                    current == cached ? new Cached(fetched, System.currentTimeMillis()) : current);
            return;
          }
        }
      }
    } catch (IOException | RuntimeException exception) {
      plugin.getLogger().fine("Não foi possível atualizar uma skin do pódio do HG.");
    } finally {
      if (connection != null) connection.disconnect();
    }
  }

  void save() {
    YamlConfiguration saved = new YamlConfiguration();
    cache.forEach(
        (id, value) -> {
          saved.set(id + ".value", value.texture.value);
          saved.set(id + ".signature", value.texture.signature);
          saved.set(id + ".updated", value.updated);
        });
    try {
      saved.save(file);
    } catch (IOException exception) {
      plugin.getLogger().warning("Falha ao salvar skins do pódio do HG.");
    }
  }

  private static final class Cached {
    final SkinTexture texture;
    final long updated;

    Cached(SkinTexture texture, long updated) {
      this.texture = texture;
      this.updated = updated;
    }
  }
}
