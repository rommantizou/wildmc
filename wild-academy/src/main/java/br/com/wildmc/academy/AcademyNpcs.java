package br.com.wildmc.academy;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.server.v1_8_R3.*;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.*;
import org.bukkit.craftbukkit.v1_8_R3.CraftServer;
import org.bukkit.craftbukkit.v1_8_R3.CraftWorld;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.scoreboard.NameTagVisibility;
import org.bukkit.scoreboard.Team;

public final class AcademyNpcs implements Listener, CommandExecutor, TabCompleter {
  private final WildAcademy plugin;
  private final Map<Integer, Npc> npcs = new LinkedHashMap<>();
  private final Map<String, String> modes = new LinkedHashMap<>();
  private EventMenus events;
  private DamageMenus damage;
  private PlayMenus playMenus;
  private final Map<UUID, Long> clicks = new HashMap<>();
  private final java.lang.reflect.Field entityId;

  AcademyNpcs(WildAcademy plugin) {
    this.plugin = plugin;
    try {
      entityId = PacketPlayInUseEntity.class.getDeclaredField("a");
      entityId.setAccessible(true);
    } catch (ReflectiveOperationException ex) {
      throw new IllegalStateException(ex);
    }
    for (String name :
        new String[] {
          "Timers",
          "Lava",
          "Eventos",
          "Digger",
          "Irregular",
          "Arena build",
          "Arenas",
          "Duels",
          "Texture",
          "Damage"
        }) {
      modes.put(name.toLowerCase(Locale.ROOT).replace(' ', '-'), name);
    }
  }

  void start() {
    events = new EventMenus(plugin);
    damage = new DamageMenus(plugin);
    playMenus = new PlayMenus(plugin);
    plugin.getCommand("wanpc").setExecutor(this);
    plugin.getCommand("wanpc").setTabCompleter(this);
    Bukkit.getPluginManager().registerEvents(this, plugin);
    if (plugin.getConfig().isConfigurationSection("npcs")) {
      for (String key : plugin.getConfig().getConfigurationSection("npcs").getKeys(false)) {
        String path = "npcs." + key;
        try {
          int id = Integer.parseInt(key);
          String mode = plugin.getConfig().getString(path + ".mode", "");
          org.bukkit.World world =
              Bukkit.getWorld(plugin.getConfig().getString(path + ".world", ""));
          if (world == null || !modes.containsKey(mode)) continue;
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
          plugin.getLogger().warning("NPC do Academy inválido: " + key);
        }
      }
    }
    for (Player p : Bukkit.getOnlinePlayers()) {
      show(p);
      intercept(p);
    }
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              for (Npc npc : npcs.values()) npc.updateCount();
            },
            20L,
            20L);
  }

  private void send(Player player, Packet packet) {
    ((CraftPlayer) player).getHandle().playerConnection.sendPacket(packet);
  }

  private void show(Player player) {
    for (Npc npc : npcs.values()) npc.show(player);
  }

  private void intercept(Player player) {
    io.netty.channel.Channel channel =
        ((CraftPlayer) player).getHandle().playerConnection.networkManager.channel;
    channel
        .eventLoop()
        .execute(
            () -> {
              if (channel.pipeline().get("wild_academy_npcs") != null) return;
              channel
                  .pipeline()
                  .addBefore(
                      "packet_handler",
                      "wild_academy_npcs",
                      new io.netty.channel.ChannelDuplexHandler() {
                        @Override
                        public void channelRead(
                            io.netty.channel.ChannelHandlerContext context, Object packet)
                            throws Exception {
                          if (packet instanceof PacketPlayInUseEntity && plugin.isEnabled()) {
                            int target = entityId.getInt(packet);
                            Bukkit.getScheduler()
                                .runTask(
                                    plugin,
                                    () -> {
                                      if (!player.isOnline()) return;
                                      for (Npc npc : npcs.values()) {
                                        if (npc.body.getId() != target
                                            || !Arrays.asList(
                                                    "eventos",
                                                    "damage",
                                                    "digger",
                                                    "irregular",
                                                    "arena-build",
                                                    "arenas",
                                                    "duels")
                                                .contains(npc.mode)) continue;
                                        if (!player.getWorld().equals(npc.at.getWorld())
                                            || player.getLocation().distanceSquared(npc.at) > 36)
                                          return;
                                        long now = System.currentTimeMillis();
                                        if (now - clicks.getOrDefault(player.getUniqueId(), 0L)
                                            < 500) return;
                                        clicks.put(player.getUniqueId(), now);
                                        if (npc.mode.equals("damage")) damage.open(player);
                                        else if (npc.mode.equals("eventos")) events.open(player);
                                        else playMenus.open(player, npc.mode);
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
    io.netty.channel.Channel channel =
        ((CraftPlayer) player).getHandle().playerConnection.networkManager.channel;
    channel
        .eventLoop()
        .execute(
            () -> {
              if (channel.pipeline().get("wild_academy_npcs") != null)
                channel.pipeline().remove("wild_academy_npcs");
            });
    clicks.remove(player.getUniqueId());
  }

  private final class Npc {
    final int id;
    final String mode;
    final Location at;
    final EntityPlayer body;
    final EntityArmorStand title, count, announcement;
    int lastCount = -1;

    Npc(int id, String mode, Location at) {
      this.id = id;
      this.mode = mode;
      this.at = at.clone();
      WorldServer world = ((CraftWorld) at.getWorld()).getHandle();
      GameProfile profile =
          new GameProfile(
              UUID.nameUUIDFromBytes(("wild-academy-npc:" + id).getBytes(StandardCharsets.UTF_8)),
              "anpc" + id);
      String value = plugin.getConfig().getString("npc-textures." + mode + ".value", "");
      String signature = plugin.getConfig().getString("npc-textures." + mode + ".signature", "");
      if (!value.isEmpty() && !signature.isEmpty())
        profile.getProperties().put("textures", new Property("textures", value, signature));
      body =
          new EntityPlayer(
              ((CraftServer) Bukkit.getServer()).getServer(),
              world,
              profile,
              new PlayerInteractManager(world));
      body.getDataWatcher().watch(10, (byte) 127);
      body.setLocation(at.getX(), at.getY(), at.getZ(), at.getYaw(), 0);
      title = new EntityArmorStand(world, at.getX(), at.getY() + 1.15, at.getZ());
      title.setInvisible(true);
      title.setSmall(true);
      title.setCustomName("§2§l" + modes.get(mode).toUpperCase(Locale.ROOT));
      title.setCustomNameVisible(true);
      count = new EntityArmorStand(world, at.getX(), at.getY() + 0.9, at.getZ());
      count.setInvisible(true);
      count.setSmall(true);
      count.setCustomNameVisible(true);
      if (mode.equals("damage")) {
        announcement = new EntityArmorStand(world, at.getX(), at.getY() + 1.4, at.getZ());
        announcement.setInvisible(true);
        announcement.setSmall(true);
        announcement.setCustomName("§6§l>> §a§lATUALIZADO §6§l<<");
        announcement.setCustomNameVisible(true);
        count.setCustomName("§e§lClique para configurar!");
      } else announcement = null;
      updateCount();
    }

    void updateCount() {
      if (mode.equals("damage")) return;
      String worldName = plugin.getConfig().getString("mode-worlds." + mode, "");
      org.bukkit.World world = worldName.isEmpty() ? null : Bukkit.getWorld(worldName);
      int players = world == null ? 0 : world.getPlayers().size();
      if (players == lastCount) return;
      lastCount = players;
      count.setCustomName("§e" + players + " jogando");
      for (Player player : Bukkit.getOnlinePlayers()) {
        if (player.getWorld().equals(at.getWorld()))
          send(
              player, new PacketPlayOutEntityMetadata(count.getId(), count.getDataWatcher(), true));
      }
    }

    void show(Player player) {
      if (!player.isOnline() || !player.getWorld().equals(at.getWorld())) return;
      Team team = player.getScoreboard().getTeam("academyNpcs");
      if (team == null) team = player.getScoreboard().registerNewTeam("academyNpcs");
      team.setNameTagVisibility(NameTagVisibility.NEVER);
      team.addEntry(body.getName());
      send(
          player,
          new PacketPlayOutPlayerInfo(
              PacketPlayOutPlayerInfo.EnumPlayerInfoAction.ADD_PLAYER, body));
      send(player, new PacketPlayOutNamedEntitySpawn(body));
      send(player, new PacketPlayOutEntityHeadRotation(body, (byte) (at.getYaw() * 256 / 360)));
      send(player, new PacketPlayOutSpawnEntityLiving(title));
      send(player, new PacketPlayOutSpawnEntityLiving(count));
      if (announcement != null) send(player, new PacketPlayOutSpawnEntityLiving(announcement));
      Bukkit.getScheduler()
          .runTaskLater(
              plugin,
              () -> {
                if (player.isOnline())
                  send(
                      player,
                      new PacketPlayOutPlayerInfo(
                          PacketPlayOutPlayerInfo.EnumPlayerInfoAction.REMOVE_PLAYER, body));
              },
              40L);
    }

    void hide(Player player) {
      send(player, new PacketPlayOutEntityDestroy(body.getId(), title.getId(), count.getId()));
      if (announcement != null) send(player, new PacketPlayOutEntityDestroy(announcement.getId()));
      send(
          player,
          new PacketPlayOutPlayerInfo(
              PacketPlayOutPlayerInfo.EnumPlayerInfoAction.REMOVE_PLAYER, body));
      Team team = player.getScoreboard().getTeam("academyNpcs");
      if (team != null) team.removeEntry(body.getName());
    }
  }

  private void later(Player player) {
    Bukkit.getScheduler()
        .runTaskLater(
            plugin,
            () -> {
              if (player.isOnline()) show(player);
            },
            10L);
  }

  @EventHandler
  public void join(PlayerJoinEvent e) {
    intercept(e.getPlayer());
    later(e.getPlayer());
  }

  @EventHandler
  public void quit(PlayerQuitEvent e) {
    removeInterceptor(e.getPlayer());
  }

  @EventHandler
  public void world(PlayerChangedWorldEvent e) {
    for (Npc npc : npcs.values()) npc.hide(e.getPlayer());
    later(e.getPlayer());
  }

  @EventHandler
  public void respawn(PlayerRespawnEvent e) {
    later(e.getPlayer());
  }

  @EventHandler
  public void disable(PluginDisableEvent e) {
    if (e.getPlugin() == plugin)
      for (Player player : Bukkit.getOnlinePlayers()) {
        removeInterceptor(player);
        for (Npc npc : npcs.values()) npc.hide(player);
      }
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!sender.hasPermission("wild.academy.npc")) {
      sender.sendMessage("§cEsse comando não existe.");
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("list")) {
      if (npcs.isEmpty()) sender.sendMessage("§eNenhum NPC posicionado.");
      for (Npc npc : npcs.values())
        sender.sendMessage("§e#" + npc.id + " §a" + modes.get(npc.mode));
      return true;
    }
    if (args.length == 2 && args[0].equalsIgnoreCase("remove")) {
      try {
        int id = Integer.parseInt(args[1]);
        Npc npc = npcs.get(id);
        if (npc == null) {
          sender.sendMessage("§cID inexistente.");
          return true;
        }
        plugin.getConfig().set("npcs." + id, null);
        plugin.saveConfig();
        npcs.remove(id);
        for (Player player : Bukkit.getOnlinePlayers()) npc.hide(player);
        sender.sendMessage("§aNPC #" + id + " removido.");
      } catch (NumberFormatException ex) {
        sender.sendMessage("§cInforme um ID numérico.");
      }
      return true;
    }
    if (args.length >= 2 && args[0].equalsIgnoreCase("set") && sender instanceof Player) {
      String mode =
          String.join("-", Arrays.copyOfRange(args, 1, args.length)).toLowerCase(Locale.ROOT);
      if (modes.containsKey(mode)) {
        Location at = ((Player) sender).getLocation();
        int id = Math.max(1, plugin.getConfig().getInt("npc-next-id", 1));
        while (npcs.containsKey(id)) id++;
        String path = "npcs." + id;
        plugin.getConfig().set(path + ".mode", mode);
        plugin.getConfig().set(path + ".world", at.getWorld().getName());
        plugin.getConfig().set(path + ".x", at.getX());
        plugin.getConfig().set(path + ".y", at.getY());
        plugin.getConfig().set(path + ".z", at.getZ());
        plugin.getConfig().set(path + ".yaw", at.getYaw());
        plugin.getConfig().set("npc-next-id", id + 1);
        plugin.saveConfig();
        Npc npc = new Npc(id, mode, at);
        npcs.put(id, npc);
        for (Player player : Bukkit.getOnlinePlayers()) npc.show(player);
        sender.sendMessage("§aNPC #" + id + " criado: " + modes.get(mode));
        return true;
      }
    }
    sender.sendMessage(
        "§e/wanpc set <"
            + String.join("|", modes.keySet())
            + "> | /wanpc remove <id> | /wanpc list");
    return true;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    if (!sender.hasPermission("wild.academy.npc")) return Collections.emptyList();
    Collection<String> choices = Collections.emptyList();
    if (args.length == 1) choices = Arrays.asList("set", "remove", "list");
    else if (args.length == 2 && args[0].equalsIgnoreCase("set")) choices = modes.keySet();
    else if (args.length == 2 && args[0].equalsIgnoreCase("remove")) {
      List<String> ids = new ArrayList<>();
      for (Integer id : npcs.keySet()) ids.add(id.toString());
      choices = ids;
    }
    List<String> result = new ArrayList<>();
    if (args.length > 0)
      for (String choice : choices)
        if (choice.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT))) result.add(choice);
    return result;
  }
}
