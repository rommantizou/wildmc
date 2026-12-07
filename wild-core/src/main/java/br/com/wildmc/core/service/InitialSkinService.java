package br.com.wildmc.core.service;

import br.com.wildmc.core.WildCorePlugin;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.*;
import org.bukkit.event.player.*;

public final class InitialSkinService implements Listener {
  private final PlayerDataService shared;
  private final List<String[]> skins = new ArrayList<>();

  public InitialSkinService(WildCorePlugin plugin) {
    shared = plugin.services().get(PlayerDataService.class);
    try (InputStreamReader reader =
        new InputStreamReader(plugin.getResource("initial-skins.yml"), StandardCharsets.UTF_8)) {
      YamlConfiguration catalog = YamlConfiguration.loadConfiguration(reader);
      for (String key : catalog.getKeys(false)) {
        String value = catalog.getString(key + ".value"),
            signature = catalog.getString(key + ".signature");
        if (value != null && signature != null) skins.add(new String[] {value, signature});
      }
    } catch (Exception ex) {
      throw new IllegalStateException("Falha ao carregar biblioteca inicial de skins", ex);
    }
    if (skins.isEmpty()) throw new IllegalStateException("Biblioteca inicial de skins vazia");
    Bukkit.getPluginManager().registerEvents(this, plugin);
  }

  @EventHandler(priority = EventPriority.NORMAL)
  public void prepare(AsyncPlayerPreLoginEvent event) {
    if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
    UUID offline =
        UUID.nameUUIDFromBytes(
            ("OfflinePlayer:" + event.getName()).getBytes(StandardCharsets.UTF_8));
    if (!offline.equals(event.getUniqueId())) return;
    YamlConfiguration skin = shared.get(offline, "skin");
    if (skin.getBoolean("initial-assigned")
        || skin.contains("value")
        || !shared.get(offline, "profile").getKeys(false).isEmpty()) return;
    String[] chosen = skins.get(ThreadLocalRandom.current().nextInt(skins.size()));
    skin.set("value", chosen[0]);
    skin.set("signature", chosen[1]);
    skin.set("initial-assigned", true);
    try {
      shared.put(offline, "skin", skin);
    } catch (RuntimeException ex) {
      event.disallow(
          AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
          "§cNão foi possível preparar sua skin. Tente novamente.");
    }
  }

  @EventHandler(priority = EventPriority.LOWEST)
  public void apply(PlayerLoginEvent event) {
    YamlConfiguration skin = shared.get(event.getPlayer().getUniqueId(), "skin");
    String value = skin.getString("value"), signature = skin.getString("signature");
    if (value == null || signature == null) return;
    try {
      Object profile =
          event.getPlayer().getClass().getMethod("getProfile").invoke(event.getPlayer());
      Object properties = profile.getClass().getMethod("getProperties").invoke(profile);
      properties.getClass().getMethod("removeAll", Object.class).invoke(properties, "textures");
      Object property =
          Class.forName("com.mojang.authlib.properties.Property")
              .getConstructor(String.class, String.class, String.class)
              .newInstance("textures", value, signature);
      properties
          .getClass()
          .getMethod("put", Object.class, Object.class)
          .invoke(properties, "textures", property);
    } catch (ReflectiveOperationException ex) {
      throw new IllegalStateException("Falha ao aplicar skin inicial", ex);
    }
  }
}
