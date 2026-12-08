package br.com.wildmc.lobby;

import com.mojang.authlib.GameProfile;
import io.netty.channel.*;
import java.io.*;
import java.util.*;
import net.minecraft.server.v1_8_R3.*;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.craftbukkit.v1_8_R3.CraftServer;
import org.bukkit.craftbukkit.v1_8_R3.CraftWorld;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.craftbukkit.v1_8_R3.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.messaging.PluginMessageListener;

final class LobbyNpcs implements Listener, CommandExecutor, PluginMessageListener {
  private final WildLobbyPlugin plugin;
  private final ShopMenus shop;
  private final Map<UUID, Long> clicks = new HashMap<>();
  private final java.lang.reflect.Field entityId;
  private final Map<Integer, Npc> npcs = new LinkedHashMap<>();
  private final Map<String, Integer> counts = new HashMap<>();
  private final Set<String> modes =
      new LinkedHashSet<>(Arrays.asList("duels", "academy", "walls", "hg", "loja"));

  LobbyNpcs(WildLobbyPlugin plugin, ShopMenus shop) {
    this.plugin = plugin;
    this.shop = shop;
    try {
      entityId = PacketPlayInUseEntity.class.getDeclaredField("a");
      entityId.setAccessible(true);
    } catch (ReflectiveOperationException ex) {
      throw new IllegalStateException(ex);
    }
  }

  void start() {
    plugin.getCommand("wnpc").setExecutor(this);
    Bukkit.getPluginManager().registerEvents(this, plugin);
    Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, "BungeeCord");
    Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, "wild:connect");
    Bukkit.getMessenger().registerIncomingPluginChannel(plugin, "BungeeCord", this);
    if (plugin.getConfig().isConfigurationSection("npcs"))
      for (String key : plugin.getConfig().getConfigurationSection("npcs").getKeys(false)) {
        try {
          int id = Integer.parseInt(key);
          String path = "npcs." + key;
          org.bukkit.World world =
              Bukkit.getWorld(plugin.getConfig().getString(path + ".world", ""));
          String mode = plugin.getConfig().getString(path + ".mode", "");
          if (world == null || !modes.contains(mode)) continue;
          npcs.put(
              id,
              new Npc(
                  id,
                  mode,
                  new Location(
                      world,
                      plugin.getConfig().getDouble(path + ".x"),
                      plugin.getConfig().getDouble(path + ".y"),
                      plugin.getConfig().getDouble(path + ".z"),
                      (float) plugin.getConfig().getDouble(path + ".yaw"),
                      0)));
        } catch (RuntimeException ex) {
          plugin.getLogger().warning("NPC invalido: " + key);
        }
      }
    for (Player player : Bukkit.getOnlinePlayers()) {
      showAll(player);
      intercept(player);
    }
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              if (Bukkit.getOnlinePlayers().isEmpty()) return;
              Player carrier = Bukkit.getOnlinePlayers().iterator().next();
              for (String mode : modes) {
                if (mode.equals("loja")) continue;
                try {
                  ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                  DataOutputStream out = new DataOutputStream(buffer);
                  out.writeUTF("PlayerCount");
                  out.writeUTF(
                      plugin
                          .getConfig()
                          .getString(
                              "npc-servers." + mode,
                              mode.equals("academy") ? "academy-lobby" : mode));
                  carrier.sendPluginMessage(plugin, "BungeeCord", buffer.toByteArray());
                } catch (IOException ex) {
                  plugin.getLogger().warning(ex.getMessage());
                }
              }
            },
            20L,
            100L);
  }

  private void send(Player p, Packet packet) {
    ((CraftPlayer) p).getHandle().playerConnection.sendPacket(packet);
  }

  private final class Npc {
    final int id;
    final String mode;
    final Location at;
    final EntityPlayer body;
    final EntityArmorStand title, count;

    Npc(int id, String mode, Location at) {
      this.id = id;
      this.mode = mode;
      this.at = at;
      WorldServer world = ((CraftWorld) at.getWorld()).getHandle();
      GameProfile profile =
          new GameProfile(
              UUID.nameUUIDFromBytes(
                  ("wild-npc-" + id).getBytes(java.nio.charset.StandardCharsets.UTF_8)),
              "wnpc" + id);
      String value = plugin.getConfig().getString("npc-textures." + mode + ".value");
      String signature = plugin.getConfig().getString("npc-textures." + mode + ".signature");
      if (value != null && signature != null && !value.isEmpty() && !signature.isEmpty()) {
        profile
            .getProperties()
            .put(
                "textures",
                new com.mojang.authlib.properties.Property("textures", value, signature));
      }
      body =
          new EntityPlayer(
              ((CraftServer) Bukkit.getServer()).getServer(),
              world,
              profile,
              new PlayerInteractManager(world));
      body.getDataWatcher().watch(10, (byte) 127);
      body.setLocation(at.getX(), at.getY(), at.getZ(), at.getYaw(), 0);
      title =
          stand(
              world,
              at.getY() + 1.15,
              mode.equals("loja") ? "§2§lLOJA" : "§2§l" + mode.toUpperCase(Locale.ROOT));
      count =
          stand(
              world,
              at.getY() + 0.9,
              mode.equals("loja")
                  ? "§eClique para comprar!"
                  : "§e" + counts.getOrDefault(mode, 0) + " jogando");
    }

    EntityArmorStand stand(WorldServer world, double y, String text) {
      EntityArmorStand stand = new EntityArmorStand(world, at.getX(), y, at.getZ());
      stand.setInvisible(true);
      stand.setSmall(true);
      stand.setCustomName(text);
      stand.setCustomNameVisible(true);
      return stand;
    }

    void show(Player p) {
      if (!p.getWorld().equals(at.getWorld())) return;
      send(
          p,
          new PacketPlayOutPlayerInfo(
              PacketPlayOutPlayerInfo.EnumPlayerInfoAction.ADD_PLAYER, body));
      send(p, new PacketPlayOutNamedEntitySpawn(body));
      send(p, new PacketPlayOutEntityHeadRotation(body, (byte) (at.getYaw() * 256 / 360)));
      if (!mode.equals("loja")) {
        Material material =
            mode.equals("duels")
                ? Material.STONE_SWORD
                : mode.equals("academy")
                    ? Material.ANVIL
                    : mode.equals("walls") ? Material.DIAMOND_PICKAXE : Material.MUSHROOM_SOUP;
        send(
            p,
            new PacketPlayOutEntityEquipment(
                body.getId(),
                0,
                CraftItemStack.asNMSCopy(new org.bukkit.inventory.ItemStack(material))));
      }
      send(p, new PacketPlayOutSpawnEntityLiving(title));
      send(p, new PacketPlayOutSpawnEntityLiving(count));
      org.bukkit.scoreboard.Team team = p.getScoreboard().getTeam("wnpcHidden");
      if (team == null) team = p.getScoreboard().registerNewTeam("wnpcHidden");
      team.setNameTagVisibility(org.bukkit.scoreboard.NameTagVisibility.NEVER);
      team.addEntry(body.getName());
      Bukkit.getScheduler()
          .runTaskLater(
              plugin,
              () -> {
                if (p.isOnline())
                  send(
                      p,
                      new PacketPlayOutPlayerInfo(
                          PacketPlayOutPlayerInfo.EnumPlayerInfoAction.REMOVE_PLAYER, body));
              },
              40L);
    }

    void hide(Player p) {
      send(p, new PacketPlayOutEntityDestroy(body.getId(), title.getId(), count.getId()));
      send(
          p,
          new PacketPlayOutPlayerInfo(
              PacketPlayOutPlayerInfo.EnumPlayerInfoAction.REMOVE_PLAYER, body));
    }
  }

  private void showAll(Player p) {
    for (Npc n : npcs.values()) n.show(p);
  }

  @EventHandler
  public void join(PlayerJoinEvent e) {
    intercept(e.getPlayer());
    later(e.getPlayer());
  }

  private void intercept(Player player) {
    Channel channel = ((CraftPlayer) player).getHandle().playerConnection.networkManager.channel;
    channel
        .eventLoop()
        .execute(
            () -> {
              if (channel.pipeline().get("wild_shop_npc") != null) return;
              channel
                  .pipeline()
                  .addBefore(
                      "packet_handler",
                      "wild_shop_npc",
                      new ChannelDuplexHandler() {
                        @Override
                        public void channelRead(ChannelHandlerContext context, Object packet)
                            throws Exception {
                          if (packet instanceof PacketPlayInUseEntity && plugin.isEnabled()) {
                            int id = entityId.getInt(packet);
                            Bukkit.getScheduler()
                                .runTask(
                                    plugin,
                                    () -> {
                                      if (!player.isOnline()) return;
                                      for (Npc npc : npcs.values()) {
                                        if (npc.body.getId() != id) continue;
                                        if (!player.getWorld().equals(npc.at.getWorld())
                                            || player.getLocation().distanceSquared(npc.at) > 36)
                                          return;
                                        long now = System.currentTimeMillis();
                                        if (now - clicks.getOrDefault(player.getUniqueId(), 0L)
                                            < 500) return;
                                        clicks.put(player.getUniqueId(), now);
                                        if (npc.mode.equals("loja")) shop.open(player);
                                        else LobbyNpcs.this.connect(player, npc.mode);
                                        return;
                                      }
                                    });
                          }
                          super.channelRead(context, packet);
                        }
                      });
            });
  }

  private void removeInterceptor(Player player) {
    Channel channel = ((CraftPlayer) player).getHandle().playerConnection.networkManager.channel;
    channel
        .eventLoop()
        .execute(
            () -> {
              if (channel.pipeline().get("wild_shop_npc") != null)
                channel.pipeline().remove("wild_shop_npc");
            });
    clicks.remove(player.getUniqueId());
  }

  private void connect(Player player, String mode) {
    String server =
        plugin
            .getConfig()
            .getString("npc-servers." + mode, mode.equals("academy") ? "academy-lobby" : mode);
    try {
      ByteArrayOutputStream buffer = new ByteArrayOutputStream();
      DataOutputStream out = new DataOutputStream(buffer);
      out.writeUTF(server);
      player.sendPluginMessage(plugin, "wild:connect", buffer.toByteArray());
    } catch (IOException ex) {
      player.sendMessage("§cO servidor " + server + " está desligado.");
      plugin.getLogger().warning("Falha ao solicitar conexão pelo NPC.");
    }
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    removeInterceptor(event.getPlayer());
  }

  @EventHandler
  public void world(PlayerChangedWorldEvent e) {
    later(e.getPlayer());
  }

  @EventHandler
  public void respawn(PlayerRespawnEvent e) {
    later(e.getPlayer());
  }

  private void later(Player p) {
    Bukkit.getScheduler()
        .runTaskLater(
            plugin,
            () -> {
              if (p.isOnline()) showAll(p);
            },
            10L);
  }

  @EventHandler
  public void disable(PluginDisableEvent e) {
    if (e.getPlugin() == plugin)
      for (Player p : Bukkit.getOnlinePlayers()) {
        removeInterceptor(p);
        for (Npc n : npcs.values()) n.hide(p);
      }
  }

  @Override
  public void onPluginMessageReceived(String channel, Player player, byte[] data) {
    try {
      DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
      if (!in.readUTF().equals("PlayerCount")) return;
      String server = in.readUTF();
      int online = in.readInt();
      for (String mode : modes)
        if (server.equalsIgnoreCase(
            plugin
                .getConfig()
                .getString(
                    "npc-servers." + mode, mode.equals("academy") ? "academy-lobby" : mode))) {
          counts.put(mode, online);
          for (Npc n : npcs.values())
            if (n.mode.equals(mode)) {
              n.count.setCustomName("§e" + online + " jogando");
              for (Player p : Bukkit.getOnlinePlayers())
                if (p.getWorld().equals(n.at.getWorld()))
                  send(
                      p,
                      new PacketPlayOutEntityMetadata(
                          n.count.getId(), n.count.getDataWatcher(), true));
            }
        }
    } catch (IOException ex) {
      plugin.getLogger().warning("Resposta invalida do proxy");
    }
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!sender.hasPermission("wild.lobby.npc")) {
      sender.sendMessage("§cEsse comando não existe.");
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("list")) {
      for (Npc n : npcs.values()) sender.sendMessage("§e#" + n.id + " §2" + n.mode);
      return true;
    }
    if (args.length == 2 && args[0].equalsIgnoreCase("remove")) {
      try {
        int id = Integer.parseInt(args[1]);
        Npc n = npcs.remove(id);
        if (n == null) {
          sender.sendMessage("§cID inexistente.");
          return true;
        }
        for (Player p : Bukkit.getOnlinePlayers()) n.hide(p);
        plugin.getConfig().set("npcs." + id, null);
        plugin.saveConfig();
        sender.sendMessage("§aNPC #" + id + " removido.");
      } catch (NumberFormatException ex) {
        sender.sendMessage("§cInforme um ID numerico.");
      }
      return true;
    }
    if (args.length == 2
        && args[0].equalsIgnoreCase("set")
        && sender instanceof Player
        && modes.contains(args[1].toLowerCase(Locale.ROOT))) {
      String mode = args[1].toLowerCase(Locale.ROOT);
      Location at = ((Player) sender).getLocation();
      int id = Math.max(1, plugin.getConfig().getInt("npc-next-id", 1));
      while (npcs.containsKey(id) || plugin.getConfig().contains("npcs." + id)) id++;
      Npc n = new Npc(id, mode, at);
      npcs.put(id, n);
      String path = "npcs." + id;
      plugin.getConfig().set(path + ".mode", mode);
      plugin.getConfig().set(path + ".world", at.getWorld().getName());
      plugin.getConfig().set(path + ".x", at.getX());
      plugin.getConfig().set(path + ".y", at.getY());
      plugin.getConfig().set(path + ".z", at.getZ());
      plugin.getConfig().set(path + ".yaw", at.getYaw());
      plugin.getConfig().set("npc-next-id", id + 1);
      plugin.saveConfig();
      for (Player p : Bukkit.getOnlinePlayers()) n.show(p);
      sender.sendMessage("§aNPC criado: #" + id + " (" + mode + ")");
      return true;
    }
    sender.sendMessage(
        "§e/wnpc set <duels|academy|walls|hg|loja> | /wnpc remove <id> | /wnpc list");
    return true;
  }
}
