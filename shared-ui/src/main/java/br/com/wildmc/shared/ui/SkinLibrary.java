package br.com.wildmc.shared.ui;

import com.google.gson.*;
import com.mojang.authlib.properties.Property;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.plugin.java.JavaPlugin;

final class SkinLibrary implements Listener {
  private final JavaPlugin plugin;
  private final File file;
  private final Map<UUID, Property> selected = new ConcurrentHashMap<>();
  private final Map<UUID, Property> original = new ConcurrentHashMap<>();
  private final Set<UUID> loading = ConcurrentHashMap.newKeySet();
  private final Map<String, Property> catalog = new ConcurrentHashMap<>();
  private final Map<String, org.bukkit.inventory.ItemStack> heads = new HashMap<>();
  private final File cacheFile;
  private final br.com.wildmc.core.service.PlayerDataService shared;

  SkinLibrary(JavaPlugin plugin) {
    this.plugin = plugin;
    file = new File(plugin.getDataFolder(), "player-skins.yml");
    cacheFile = new File(plugin.getDataFolder(), "skin-cache.yml");
    shared =
        ((br.com.wildmc.core.WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(br.com.wildmc.core.service.PlayerDataService.class);
    shared.migrate(file, "skin");
  }

  void start() {
    if (cacheFile.exists())
      try (Reader reader =
          new InputStreamReader(new FileInputStream(cacheFile), StandardCharsets.UTF_8)) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(reader);
        for (String name : yaml.getKeys(false)) {
          String value = yaml.getString(name + ".value"),
              signature = yaml.getString(name + ".signature");
          if (value != null && signature != null)
            catalog.put(name, new Property("textures", value, signature));
        }
      } catch (IOException ex) {
        throw new IllegalStateException("Falha ao ler cache de skins", ex);
      }
    if (file.exists())
      try (Reader reader =
          new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(reader);
        for (String id : yaml.getKeys(false)) {
          String value = yaml.getString(id + ".value"),
              signature = yaml.getString(id + ".signature");
          if (value != null && signature != null)
            selected.put(UUID.fromString(id), new Property("textures", value, signature));
        }
      } catch (Exception ex) {
        throw new IllegalStateException("Falha ao ler skins salvas", ex);
      }
    Bukkit.getPluginManager().registerEvents(this, plugin);
    for (Player player : Bukkit.getOnlinePlayers()) remember(player);
  }

  private void remember(Player player) {
    Collection<Property> properties =
        ((CraftPlayer) player).getProfile().getProperties().get("textures");
    if (!properties.isEmpty()) original.put(player.getUniqueId(), properties.iterator().next());
  }

  @EventHandler
  public void login(PlayerLoginEvent e) {
    remember(e.getPlayer());
    YamlConfiguration row = shared.get(e.getPlayer().getUniqueId(), "skin");
    String value = row.getString("value"), signature = row.getString("signature");
    if (value != null && signature != null)
      selected.put(e.getPlayer().getUniqueId(), new Property("textures", value, signature));
    else selected.remove(e.getPlayer().getUniqueId());
    Property skin = selected.get(e.getPlayer().getUniqueId());
    if (skin != null) apply(e.getPlayer(), skin);
  }

  private void apply(Player player, Property skin) {
    com.mojang.authlib.GameProfile profile = ((CraftPlayer) player).getProfile();
    profile.getProperties().removeAll("textures");
    if (skin != null) profile.getProperties().put("textures", skin);
  }

  private void refresh(Player player) {
    org.bukkit.Location location = player.getLocation().clone();
    net.minecraft.server.v1_8_R3.EntityPlayer handle = ((CraftPlayer) player).getHandle();
    net.minecraft.server.v1_8_R3.PacketPlayOutPlayerInfo remove =
        new net.minecraft.server.v1_8_R3.PacketPlayOutPlayerInfo(
            net.minecraft.server.v1_8_R3.PacketPlayOutPlayerInfo.EnumPlayerInfoAction.REMOVE_PLAYER,
            handle);
    net.minecraft.server.v1_8_R3.PacketPlayOutPlayerInfo add =
        new net.minecraft.server.v1_8_R3.PacketPlayOutPlayerInfo(
            net.minecraft.server.v1_8_R3.PacketPlayOutPlayerInfo.EnumPlayerInfoAction.ADD_PLAYER,
            handle);
    for (Player viewer : Bukkit.getOnlinePlayers()) {
      if (viewer != player && !viewer.canSee(player)) continue;
      net.minecraft.server.v1_8_R3.PlayerConnection connection =
          ((CraftPlayer) viewer).getHandle().playerConnection;
      connection.sendPacket(remove);
      connection.sendPacket(add);
      if (viewer != player && viewer.getWorld().equals(player.getWorld())) {
        viewer.hidePlayer(player);
        viewer.showPlayer(player);
      }
    }
    org.bukkit.World alternate = null;
    for (org.bukkit.World candidate : Bukkit.getWorlds()) {
      if (candidate != location.getWorld()
          && candidate.getEnvironment() != location.getWorld().getEnvironment()) {
        alternate = candidate;
        break;
      }
    }
    boolean flight = player.getAllowFlight(), flying = player.isFlying();
    float fall = player.getFallDistance();
    if (alternate != null) {
      org.bukkit.Location transit = alternate.getSpawnLocation();
      transit.setY(Math.max(80, transit.getY()));
      try {
        if (player.teleport(transit)) {
          if (!player.teleport(location)) {
            player.sendMessage(
                "§cNão foi possível retornar à posição original. Use /perfil após voltar ao"
                    + " lobby.");
          }
        }
      } finally {
        player.setAllowFlight(flight);
        if (flight) player.setFlying(flying);
        player.setFallDistance(fall);
        player.updateInventory();
      }
    } else {
      player.sendMessage(
          "§eA skin foi atualizada para os outros jogadores. Para atualizar sua visão, reconecte.");
    }
  }

  private void save(Player player) throws IOException {
    YamlConfiguration row = new YamlConfiguration();
    Property current = selected.get(player.getUniqueId());
    if (current != null) {
      row.set("value", current.getValue());
      row.set("signature", current.getSignature());
    }
    shared.put(player.getUniqueId(), "skin", row);
    YamlConfiguration yaml = new YamlConfiguration();
    selected.forEach(
        (id, skin) -> {
          yaml.set(id + ".value", skin.getValue());
          yaml.set(id + ".signature", skin.getSignature());
        });
    try (Writer writer =
        new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
      writer.write(yaml.saveToString());
    }
  }

  private JsonObject get(String address) throws IOException {
    HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
    connection.setConnectTimeout(5000);
    connection.setReadTimeout(5000);
    try {
      if (connection.getResponseCode() != 200) throw new IOException("Perfil indisponivel");
      try (Reader reader =
          new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8)) {
        return new JsonParser().parse(reader).getAsJsonObject();
      }
    } finally {
      connection.disconnect();
    }
  }

  private Property fetch(String name) throws IOException {
    JsonObject account = get("https://api.mojang.com/users/profiles/minecraft/" + name);
    JsonObject profile =
        get(
            "https://sessionserver.mojang.com/session/minecraft/profile/"
                + account.get("id").getAsString()
                + "?unsigned=false");
    for (JsonElement element : profile.getAsJsonArray("properties")) {
      JsonObject property = element.getAsJsonObject();
      if (property.get("name").getAsString().equals("textures") && property.has("signature"))
        return new Property(
            "textures",
            property.get("value").getAsString(),
            property.get("signature").getAsString());
    }
    throw new IOException("Textura assinada indisponivel");
  }

  private void saveCache() {
    YamlConfiguration yaml = new YamlConfiguration();
    catalog.forEach(
        (name, skin) -> {
          yaml.set(name + ".value", skin.getValue());
          yaml.set(name + ".signature", skin.getSignature());
        });
    try (Writer writer =
        new OutputStreamWriter(new FileOutputStream(cacheFile), StandardCharsets.UTF_8)) {
      writer.write(yaml.saveToString());
    } catch (IOException ex) {
      plugin.getLogger().log(java.util.logging.Level.WARNING, "Falha ao salvar cache de skins", ex);
    }
  }

  void preload(String[] names, Runnable refresh) {
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            () -> {
              for (String name : names) {
                if (!plugin.isEnabled()) return;
                String key = name.toLowerCase(Locale.ROOT);
                if (catalog.containsKey(key)) continue;
                try {
                  Property skin = fetch(name);
                  catalog.put(key, skin);
                  Bukkit.getScheduler()
                      .runTask(
                          plugin,
                          () -> {
                            heads.remove(key);
                            saveCache();
                            refresh.run();
                          });
                } catch (Exception ex) {
                  plugin
                      .getLogger()
                      .warning(
                          "Nao foi possivel pre-carregar skin de "
                              + name
                              + "; nova tentativa no proximo inicio.");
                }
              }
            });
  }

  org.bukkit.inventory.ItemStack head(String name) {
    String key = name.toLowerCase(Locale.ROOT);
    org.bukkit.inventory.ItemStack cached = heads.get(key);
    if (cached != null) return cached.clone();
    org.bukkit.inventory.ItemStack item =
        new org.bukkit.inventory.ItemStack(org.bukkit.Material.SKULL_ITEM, 1, (short) 3);
    Property skin = catalog.get(key);
    if (skin != null) {
      com.mojang.authlib.GameProfile profile =
          new com.mojang.authlib.GameProfile(
              UUID.nameUUIDFromBytes(("wild-skin:" + key).getBytes(StandardCharsets.UTF_8)), name);
      profile.getProperties().put("textures", skin);
      net.minecraft.server.v1_8_R3.ItemStack nms =
          org.bukkit.craftbukkit.v1_8_R3.inventory.CraftItemStack.asNMSCopy(item);
      net.minecraft.server.v1_8_R3.NBTTagCompound tag =
          new net.minecraft.server.v1_8_R3.NBTTagCompound();
      tag.set(
          "SkullOwner",
          net.minecraft.server.v1_8_R3.GameProfileSerializer.serialize(
              new net.minecraft.server.v1_8_R3.NBTTagCompound(), profile));
      nms.setTag(tag);
      item = org.bukkit.craftbukkit.v1_8_R3.inventory.CraftItemStack.asBukkitCopy(nms);
    }
    heads.put(key, item.clone());
    return item;
  }

  void select(Player player, String name) {
    UUID uuid = player.getUniqueId();
    if (!loading.add(uuid)) {
      player.sendMessage("§eAguarde a consulta anterior.");
      return;
    }
    player.sendMessage("§eCarregando skin salva...");
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            () -> {
              Property result = null;
              try {
                result = catalog.get(name.toLowerCase(Locale.ROOT));
              } catch (Exception ex) {
                plugin.getLogger().warning("Skin indisponivel para " + name);
              }
              final Property skin = result;
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      () -> {
                        loading.remove(uuid);
                        Player online = Bukkit.getPlayer(uuid);
                        if (online == null) return;
                        if (skin == null) {
                          online.sendMessage(
                              "§cEssa skin ainda não está disponível no cache. Aguarde o"
                                  + " carregamento inicial.");
                          return;
                        }
                        Property previous = selected.put(uuid, skin);
                        try {
                          save(online);
                          apply(online, skin);
                          refresh(online);
                          online.sendMessage("§aSkin atualizada!");
                        } catch (IOException ex) {
                          if (previous == null) selected.remove(uuid);
                          else selected.put(uuid, previous);
                          online.sendMessage("§cNão foi possível salvar a skin.");
                        }
                      });
            });
  }

  boolean hasCustomSkin(Player player) {
    return selected.containsKey(player.getUniqueId());
  }

  void restore(Player player) {
    if (!hasCustomSkin(player)) return;
    Property previous = selected.remove(player.getUniqueId());
    try {
      save(player);
      apply(player, original.get(player.getUniqueId()));
      refresh(player);
      player.sendMessage("§aSkin original restaurada!");
    } catch (IOException ex) {
      if (previous != null) selected.put(player.getUniqueId(), previous);
      player.sendMessage("§cNão foi possível restaurar a skin.");
    }
  }
}
