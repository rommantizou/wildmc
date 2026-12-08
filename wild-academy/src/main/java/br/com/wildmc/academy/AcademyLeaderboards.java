package br.com.wildmc.academy;

import br.com.wildmc.core.WildCorePlugin;
import java.sql.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.server.PluginDisableEvent;

final class AcademyLeaderboards implements Listener, CommandExecutor, TabCompleter {
  private final WildAcademy plugin;
  private final WildCorePlugin core;
  private final Map<Integer, Board> boards = new LinkedHashMap<>();
  private final Map<String, List<String>> results = new HashMap<>();
  private final Set<UUID> stale = new HashSet<>();
  private boolean busy;
  private final Set<Integer> interactiveIds = java.util.concurrent.ConcurrentHashMap.newKeySet();
  private static final String INTERCEPTOR = "wild_academy_holograms";
  private final Map<UUID, Long> clicks = new HashMap<>();

  AcademyLeaderboards(WildAcademy plugin) throws SQLException {
    this.plugin = plugin;
    core = (WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core");
    try (Connection db = core.database().openConnection();
        Statement sql = db.createStatement()) {
      sql.executeUpdate(
          "CREATE TABLE IF NOT EXISTS wild_academy_leaderboard (player_uuid VARCHAR(36) PRIMARY"
              + " KEY, player_name VARCHAR(16) NOT NULL, ranking BIGINT NOT NULL DEFAULT 0,"
              + " max_streak BIGINT NOT NULL DEFAULT 0)");
      sql.executeUpdate(
          "INSERT IGNORE INTO wild_academy_leaderboard (player_uuid,player_name,max_streak) SELECT"
              + " player_uuid,LEFT(player_uuid,8),killstreak FROM wild_academy_stats");
    }
    for (String id : plugin.getConfig().getStringList("leaderboard-entities"))
      try {
        stale.add(UUID.fromString(id));
      } catch (IllegalArgumentException ignored) {
      }
    for (World world : Bukkit.getWorlds())
      for (Entity entity : world.getEntities())
        if (stale.contains(entity.getUniqueId())) entity.remove();
    Bukkit.getPluginManager().registerEvents(this, plugin);
    plugin.getCommand("walb").setExecutor(this);
    plugin.getCommand("walb").setTabCompleter(this);
    if (plugin.getConfig().isConfigurationSection("leaderboards"))
      for (String key : plugin.getConfig().getConfigurationSection("leaderboards").getKeys(false)) {
        String path = "leaderboards." + key;
        World world = Bukkit.getWorld(plugin.getConfig().getString(path + ".world", ""));
        if (world == null) continue;
        try {
          int id = Integer.parseInt(key);
          String type = plugin.getConfig().getString(path + ".type", "");
          if (valid(type))
            boards.put(
                id,
                new Board(
                    type,
                    new Location(
                        world,
                        plugin.getConfig().getDouble(path + ".x"),
                        plugin.getConfig().getDouble(path + ".y"),
                        plugin.getConfig().getDouble(path + ".z"))));
        } catch (NumberFormatException ignored) {
        }
      }
    for (Map.Entry<Integer, Board> entry : boards.entrySet()) {
      String path = "leaderboards." + entry.getKey() + ".selector";
      Board board = entry.getValue();
      if (plugin.getConfig().contains(path + ".x"))
        board.moveSelector(
            new Location(
                board.lines.get(0).getWorld(),
                plugin.getConfig().getDouble(path + ".x"),
                plugin.getConfig().getDouble(path + ".y"),
                plugin.getConfig().getDouble(path + ".z")));
    }
    persistEntities();
    for (Player player : Bukkit.getOnlinePlayers()) {
      record(player, 0);
      intercept(player);
    }
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              for (Player player : Bukkit.getOnlinePlayers())
                for (Board board : boards.values()) board.sync(player);
            },
            1L,
            20L);
    Bukkit.getScheduler().runTaskTimer(plugin, () -> refresh(), 1L, 600L);
  }

  private boolean valid(String type) {
    return Arrays.asList("ranking", "kills", "maxstreak").contains(type);
  }

  private void record(Player player, long streak) {
    UUID id = player.getUniqueId();
    String name = player.getName();
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            () -> {
              try (Connection db = core.database().openConnection();
                  PreparedStatement q =
                      db.prepareStatement(
                          "INSERT INTO wild_academy_leaderboard"
                              + " (player_uuid,player_name,max_streak) VALUES (?,?,?) ON DUPLICATE"
                              + " KEY UPDATE"
                              + " player_name=VALUES(player_name),max_streak=GREATEST(max_streak,VALUES(max_streak))")) {
                q.setString(1, id.toString());
                q.setString(2, name);
                q.setLong(3, streak);
                q.executeUpdate();
              } catch (SQLException ex) {
                plugin.getLogger().warning("Falha ao atualizar nome e recorde da leaderboard.");
              }
            });
  }

  void streak(Player player, long value) {
    record(player, value);
  }

  void addXp(Player player, long amount) {
    UUID id = player.getUniqueId();
    String name = player.getName();
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            () -> {
              try (Connection db = core.database().openConnection();
                  PreparedStatement q =
                      db.prepareStatement(
                          "INSERT INTO wild_academy_leaderboard (player_uuid,player_name,ranking)"
                              + " VALUES (?,?,?) ON DUPLICATE KEY UPDATE"
                              + " player_name=VALUES(player_name),ranking=ranking+VALUES(ranking)")) {
                q.setString(1, id.toString());
                q.setString(2, name);
                q.setLong(3, amount);
                q.executeUpdate();
              } catch (SQLException ex) {
                plugin.getLogger().warning("Falha ao salvar XP do Academy.");
              }
            });
  }

  @EventHandler
  public void interact(PlayerInteractAtEntityEvent event) {
    if (select(event.getPlayer(), event.getRightClicked())) event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.LOWEST)
  public void clickText(PlayerInteractEvent event) {
    switch (event.getAction()) {
      case LEFT_CLICK_AIR:
      case LEFT_CLICK_BLOCK:
      case RIGHT_CLICK_AIR:
      case RIGHT_CLICK_BLOCK:
        break;
      default:
        return;
    }
    if (clickNearbyText(event.getPlayer())) event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.LOWEST)
  public void swing(PlayerAnimationEvent event) {
    if (clickNearbyText(event.getPlayer())) event.setCancelled(true);
  }

  private void intercept(Player player) {
    io.netty.channel.Channel channel =
        ((org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer) player)
            .getHandle()
            .playerConnection
            .networkManager
            .channel;
    channel
        .eventLoop()
        .execute(
            () -> {
              if (!channel.isActive() || channel.pipeline().get("packet_handler") == null) return;
              if (channel.pipeline().get(INTERCEPTOR) != null)
                channel.pipeline().remove(INTERCEPTOR);
              channel
                  .pipeline()
                  .addBefore(
                      "packet_handler",
                      INTERCEPTOR,
                      new HologramPacketHandler(
                          interactiveIds::contains,
                          id -> {
                            if (plugin.isEnabled())
                              Bukkit.getScheduler()
                                  .runTask(
                                      plugin,
                                      () -> {
                                        if (player.isOnline()) clickNearbyText(player);
                                      });
                          }));
            });
  }

  private void removeInterceptor(Player player) {
    io.netty.channel.Channel channel =
        ((org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer) player)
            .getHandle()
            .playerConnection
            .networkManager
            .channel;
    channel
        .eventLoop()
        .execute(
            () -> {
              if (channel.pipeline().get(INTERCEPTOR) != null)
                channel.pipeline().remove(INTERCEPTOR);
            });
  }

  private int textWidth(String text) {
    String plain = ChatColor.stripColor(text == null ? "" : text);
    try {
      return org.bukkit.map.MinecraftFont.Font.getWidth(plain)
          + (text != null && text.contains("§l") ? plain.length() : 0);
    } catch (IllegalArgumentException exception) {
      return plain.length() * 6;
    }
  }

  private boolean clickNearbyText(Player player) {
    Location eye = player.getEyeLocation();
    org.bukkit.util.Vector direction = eye.getDirection();
    Board target = null;
    boolean selector = false;
    double nearest = Double.POSITIVE_INFINITY;
    for (Board board : boards.values()) {
      for (List<ArmorStand> group : Arrays.asList(board.selector, board.lines)) {
        for (ArmorStand line : group) {
          if (!line.isValid() || !eye.getWorld().equals(line.getWorld())) continue;
          Location at = line.getLocation();
          double distance =
              HologramLineHitbox.intersect(
                  eye.getX(),
                  eye.getY(),
                  eye.getZ(),
                  direction.getX(),
                  direction.getY(),
                  direction.getZ(),
                  at.getX(),
                  at.getY() + HologramLineHitbox.labelHeight(line.isMarker(), line.isSmall()),
                  at.getZ(),
                  textWidth(line.getCustomName()));
          if (!Double.isNaN(distance) && distance < nearest) {
            target = board;
            selector = group == board.selector;
            nearest = distance;
          }
        }
      }
    }
    if (target == null) return false;
    long now = System.currentTimeMillis();
    if (now - clicks.getOrDefault(player.getUniqueId(), 0L) < 350) return true;
    clicks.put(player.getUniqueId(), now);
    if (selector) {
      target.type =
          target.type.equals("ranking")
              ? "kills"
              : target.type.equals("kills") ? "maxstreak" : "ranking";
      target.page = 0;
      for (Map.Entry<Integer, Board> entry : boards.entrySet())
        if (entry.getValue() == target)
          plugin.getConfig().set("leaderboards." + entry.getKey() + ".type", target.type);
      plugin.saveConfig();
    } else target.page = (target.page + 1) % 10;
    player.playSound(player.getLocation(), Sound.WOOD_CLICK, 1.0f, 1.0f);
    target.render();
    return true;
  }

  @EventHandler
  public void interact(PlayerInteractEntityEvent event) {
    if (interactiveIds.contains(event.getRightClicked().getEntityId())) {
      clickNearbyText(event.getPlayer());
      event.setCancelled(true);
    }
  }

  @EventHandler
  public void hit(org.bukkit.event.entity.EntityDamageByEntityEvent event) {
    if (event.getDamager() instanceof Player
        && interactiveIds.contains(event.getEntity().getEntityId())) {
      clickNearbyText((Player) event.getDamager());
      event.setCancelled(true);
    }
  }

  private boolean select(Player player, Entity entity) {
    if (!interactiveIds.contains(entity.getEntityId())) return false;
    clickNearbyText(player);
    return true;
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    removeInterceptor(event.getPlayer());
    clicks.remove(event.getPlayer().getUniqueId());
    for (Board board : boards.values()) board.forget(event.getPlayer());
  }

  @EventHandler
  public void world(PlayerChangedWorldEvent event) {
    for (Board board : boards.values()) board.forget(event.getPlayer());
  }

  @EventHandler
  public void join(PlayerJoinEvent event) {
    record(event.getPlayer(), 0);
    intercept(event.getPlayer());
  }

  @EventHandler
  public void chunk(org.bukkit.event.world.ChunkLoadEvent event) {
    for (Entity e : event.getChunk().getEntities()) if (stale.remove(e.getUniqueId())) e.remove();
    Bukkit.getScheduler()
        .runTask(
            plugin,
            () -> {
              if (!event.getChunk().isLoaded()) return;
              boolean restored = false;
              for (Board board : boards.values()) restored |= board.restore(event.getChunk());
              if (restored) persistEntities();
            });
  }

  private void refresh() {
    if (busy) return;
    busy = true;
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            () -> {
              Map<String, List<String>> loaded = new HashMap<>();
              try (Connection db = core.database().openConnection()) {
                for (String type : Arrays.asList("ranking", "kills", "maxstreak")) {
                  String value =
                      type.equals("kills")
                          ? "s.kills"
                          : type.equals("ranking")
                              ? "l.ranking"
                              : "GREATEST(l.max_streak,COALESCE(s.killstreak,0))";
                  List<String> lines = new ArrayList<>();
                  try (Statement query = db.createStatement();
                      ResultSet rows =
                          query.executeQuery(
                              "SELECT l.player_name,"
                                  + value
                                  + " AS points FROM wild_academy_leaderboard l LEFT JOIN"
                                  + " wild_academy_stats s ON s.player_uuid=l.player_uuid WHERE "
                                  + value
                                  + ">0 ORDER BY points DESC,l.player_name ASC LIMIT 100")) {
                    while (rows.next())
                      lines.add(
                          "§7"
                              + rows.getString(1)
                              + " §7- §e"
                              + String.format(Locale.US, "%,d", rows.getLong(2)));
                  }
                  loaded.put(type, lines);
                }
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        () -> {
                          results.clear();
                          results.putAll(loaded);
                          busy = false;
                          for (Board board : boards.values()) board.render();
                        });
              } catch (SQLException ex) {
                Bukkit.getScheduler().runTask(plugin, () -> busy = false);
                plugin.getLogger().warning("Falha ao consultar leaderboards do Academy.");
              }
            });
  }

  private void persistEntities() {
    List<String> ids = new ArrayList<>();
    for (UUID id : stale) ids.add(id.toString());
    for (Board b : boards.values()) {
      for (ArmorStand line : b.lines) ids.add(line.getUniqueId().toString());
      for (ArmorStand line : b.selector) ids.add(line.getUniqueId().toString());
    }
    plugin.getConfig().set("leaderboard-entities", ids);
    plugin.saveConfig();
  }

  @EventHandler
  public void disable(PluginDisableEvent event) {
    if (event.getPlugin() == plugin) {
      for (Player player : Bukkit.getOnlinePlayers()) removeInterceptor(player);
      for (Board board : boards.values()) board.remove();
    }
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!sender.hasPermission("wild.academy.leaderboard")) {
      sender.sendMessage("§cEsse comando não existe.");
      return true;
    }
    if (args.length == 2
        && args[0].equalsIgnoreCase("set")
        && args[1].equalsIgnoreCase("selector")) {
      if (boards.size() != 1) {
        sender.sendMessage("§cÉ necessário ter uma única leaderboard. Consulte /walb list.");
        return true;
      }
      return onCommand(
          sender,
          command,
          label,
          new String[] {"selector", boards.keySet().iterator().next().toString()});
    }
    if (args.length == 3
        && args[0].equalsIgnoreCase("selector")
        && args[1].equalsIgnoreCase("remove")) {
      try {
        int id = Integer.parseInt(args[2]);
        Board board = boards.get(id);
        if (board == null) {
          sender.sendMessage("§cLeaderboard não encontrada.");
          return true;
        }
        board.removeSelector();
        plugin.getConfig().set("leaderboards." + id + ".selector", null);
        persistEntities();
        sender.sendMessage("§aSeletor removido. A leaderboard foi mantida.");
      } catch (NumberFormatException ex) {
        sender.sendMessage("§cID inválido.");
      }
      return true;
    }
    if (args.length == 2 && args[0].equalsIgnoreCase("selector") && sender instanceof Player) {
      try {
        int id = Integer.parseInt(args[1]);
        Board board = boards.get(id);
        if (board == null) {
          sender.sendMessage("§cLeaderboard não encontrada.");
          return true;
        }
        Location at = ((Player) sender).getLocation().clone().add(0, 1, 0);
        board.moveSelector(at);
        String path = "leaderboards." + id + ".selector";
        plugin.getConfig().set(path + ".x", at.getX());
        plugin.getConfig().set(path + ".y", at.getY());
        plugin.getConfig().set(path + ".z", at.getZ());
        persistEntities();
        sender.sendMessage("§aSeletor posicionado para o ID " + id);
      } catch (NumberFormatException ex) {
        sender.sendMessage("§cID inválido.");
      }
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("set")) {
      if (!(sender instanceof Player)) {
        sender.sendMessage("Use este comando dentro do jogo.");
        return true;
      }
      String type = "ranking";
      if (!boards.isEmpty()) {
        sender.sendMessage("§cJá existe uma leaderboard. Use /walb list para consultar o ID.");
        return true;
      }
      int id = Math.max(1, plugin.getConfig().getInt("leaderboard-next-id", 1));
      while (boards.containsKey(id)) id++;
      Location at = ((Player) sender).getLocation().clone().add(0, 2.8, 0);
      boards.put(id, new Board(type, at));
      String path = "leaderboards." + id;
      plugin.getConfig().set(path + ".type", type);
      plugin.getConfig().set(path + ".world", at.getWorld().getName());
      plugin.getConfig().set(path + ".x", at.getX());
      plugin.getConfig().set(path + ".y", at.getY());
      plugin.getConfig().set(path + ".z", at.getZ());
      plugin.getConfig().set("leaderboard-next-id", id + 1);
      persistEntities();
      sender.sendMessage("§aLeaderboard criada! ID: §f" + id);
      return true;
    }
    if (args.length == 2 && args[0].equalsIgnoreCase("remove")) {
      int id;
      try {
        id = Integer.parseInt(args[1]);
      } catch (NumberFormatException ex) {
        sender.sendMessage("§cID inválido.");
        return true;
      }
      Board board = boards.remove(id);
      if (board == null) {
        sender.sendMessage("§cLeaderboard não encontrada.");
        return true;
      }
      board.remove();
      plugin.getConfig().set("leaderboards." + id, null);
      persistEntities();
      sender.sendMessage("§aLeaderboard removida.");
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("list")) {
      for (Map.Entry<Integer, Board> entry : boards.entrySet())
        sender.sendMessage("§e#" + entry.getKey() + " §f" + entry.getValue().type);
      if (boards.isEmpty()) sender.sendMessage("§7Nenhuma leaderboard posicionada.");
      return true;
    }
    sender.sendMessage(
        "§e/walb set §7| §e/walb set selector §7| §e/walb selector remove <id> §7| §e/walb remove"
            + " <id> §7| §e/walb list");
    return true;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    if (!sender.hasPermission("wild.academy.leaderboard")) return Collections.emptyList();
    List<String> values = new ArrayList<>();
    if (args.length == 1) values.addAll(Arrays.asList("set", "selector", "remove", "list"));
    else if (args.length == 2
        && (args[0].equalsIgnoreCase("selector") || args[0].equalsIgnoreCase("remove"))) {
      for (Integer id : boards.keySet()) values.add(id.toString());
      if (args[0].equalsIgnoreCase("selector")) values.add("remove");
    } else if (args.length == 3
        && args[0].equalsIgnoreCase("selector")
        && args[1].equalsIgnoreCase("remove"))
      for (Integer id : boards.keySet()) values.add(id.toString());
    List<String> matches = new ArrayList<>();
    for (String v : values)
      if (v.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT))) matches.add(v);
    return matches;
  }

  private void send(Player player, net.minecraft.server.v1_8_R3.Packet packet) {
    ((org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer) player)
        .getHandle()
        .playerConnection
        .sendPacket(packet);
  }

  private final class ClickProxy {
    final net.minecraft.server.v1_8_R3.EntitySlime entity;
    final Location at;
    final Set<UUID> viewers = new HashSet<>();

    ClickProxy(List<ArmorStand> lines) {
      Location top = lines.get(0).getLocation();
      at = top.clone();
      entity =
          new net.minecraft.server.v1_8_R3.EntitySlime(
              ((org.bukkit.craftbukkit.v1_8_R3.CraftWorld) top.getWorld()).getHandle());
      entity.setInvisible(true);
      update(lines);
      interactiveIds.add(entity.getId());
    }

    void update(List<ArmorStand> lines) {
      Location top = lines.get(0).getLocation();
      double low = Double.POSITIVE_INFINITY, high = Double.NEGATIVE_INFINITY;
      int width = 1;
      for (ArmorStand line : lines) {
        double y =
            line.getLocation().getY()
                + HologramLineHitbox.labelHeight(line.isMarker(), line.isSmall());
        low = Math.min(low, y - 0.25);
        high = Math.max(high, y + 0.05);
        width = Math.max(width, textWidth(line.getCustomName()));
      }
      int size =
          Math.max(1, (int) Math.ceil(Math.max(high - low, width * 0.02666667 + 0.1) / 0.51));
      double y = (low + high - size * 0.51) / 2;
      if (entity.getSize() == size && Math.abs(at.getY() - y) < 0.0001) return;
      at.setY(y);
      entity.setSize(size);
      entity.setLocation(at.getX(), at.getY(), at.getZ(), 0, 0);
      for (UUID id : viewers) {
        Player player = Bukkit.getPlayer(id);
        if (player != null && player.isOnline())
          send(player, new net.minecraft.server.v1_8_R3.PacketPlayOutSpawnEntityLiving(entity));
      }
    }

    void sync(Player player) {
      boolean near =
          player.getWorld().equals(at.getWorld())
              && player.getLocation().distanceSquared(at) < 4096;
      if (near && viewers.add(player.getUniqueId()))
        send(player, new net.minecraft.server.v1_8_R3.PacketPlayOutSpawnEntityLiving(entity));
      else if (!near) forget(player);
    }

    void forget(Player player) {
      if (viewers.remove(player.getUniqueId()) && player.isOnline())
        send(player, new net.minecraft.server.v1_8_R3.PacketPlayOutEntityDestroy(entity.getId()));
    }

    void remove() {
      interactiveIds.remove(entity.getId());
      for (Player player : Bukkit.getOnlinePlayers()) forget(player);
      viewers.clear();
    }
  }

  private final class Board {
    String type;
    int page;
    final Location anchor;
    Location selectorAnchor;
    final List<ArmorStand> lines = new ArrayList<>();
    final List<ArmorStand> selector = new ArrayList<>();
    private ClickProxy pageProxy;
    private ClickProxy selectorProxy;

    Board(String type, Location at) {
      this.type = type;
      anchor = at.clone();
      spawnLines();
      render();
      pageProxy = new ClickProxy(lines);
    }

    void spawnLines() {
      for (int i = 0; i < 12; i++) {
        ArmorStand line =
            anchor.getWorld().spawn(anchor.clone().subtract(0, i * 0.25, 0), ArmorStand.class);
        line.setVisible(false);
        line.setGravity(false);
        line.setSmall(true);
        line.setMarker(true);
        line.setCustomNameVisible(true);
        lines.add(line);
        interactiveIds.add(line.getEntityId());
      }
    }

    boolean inChunk(Location at, org.bukkit.Chunk chunk) {
      return at != null
          && at.getWorld().equals(chunk.getWorld())
          && (at.getBlockX() >> 4) == chunk.getX()
          && (at.getBlockZ() >> 4) == chunk.getZ();
    }

    void removeReloaded(org.bukkit.Chunk chunk, List<ArmorStand> old) {
      Set<UUID> ids = new HashSet<>();
      for (ArmorStand line : old) {
        ids.add(line.getUniqueId());
        interactiveIds.remove(line.getEntityId());
      }
      for (Entity entity : chunk.getEntities())
        if (ids.contains(entity.getUniqueId())) entity.remove();
    }

    boolean restore(org.bukkit.Chunk chunk) {
      boolean changed = false;
      if (inChunk(anchor, chunk) && !lines.get(0).isValid()) {
        removeReloaded(chunk, lines);
        lines.clear();
        if (pageProxy != null) pageProxy.remove();
        pageProxy = null;
        spawnLines();
        render();
        pageProxy = new ClickProxy(lines);
        changed = true;
      }
      if (inChunk(selectorAnchor, chunk) && !selector.isEmpty() && !selector.get(0).isValid()) {
        Location at = selectorAnchor.clone();
        removeReloaded(chunk, selector);
        moveSelector(at);
        changed = true;
      }
      return changed;
    }

    void sync(Player player) {
      if (pageProxy != null) pageProxy.sync(player);
      if (selectorProxy != null) selectorProxy.sync(player);
    }

    void forget(Player player) {
      if (pageProxy != null) pageProxy.forget(player);
      if (selectorProxy != null) selectorProxy.forget(player);
    }

    void removeSelector() {
      for (ArmorStand line : selector) {
        interactiveIds.remove(line.getEntityId());
        line.remove();
      }
      selector.clear();
      if (selectorProxy != null) selectorProxy.remove();
      selectorProxy = null;
      selectorAnchor = null;
    }

    void moveSelector(Location at) {
      removeSelector();
      selectorAnchor = at.clone();
      for (int i = 0; i < 5; i++) {
        ArmorStand line = at.getWorld().spawn(at.clone().subtract(0, i * 0.3, 0), ArmorStand.class);
        line.setVisible(false);
        line.setGravity(false);
        line.setSmall(true);
        line.setCustomNameVisible(true);
        line.setMarker(false);
        selector.add(line);
        interactiveIds.add(line.getEntityId());
      }
      renderSelector();
      selectorProxy = new ClickProxy(selector);
    }

    void renderSelector() {
      String[] text = {
        "§2§lSELECIONE:",
        (type.equals("ranking") ? "§a" : "§7") + "Ranking",
        (type.equals("kills") ? "§a" : "§7") + "Kills",
        (type.equals("maxstreak") ? "§a" : "§7") + "Max. Streak",
        "§eClique para alterar!"
      };
      for (int i = 0; i < selector.size(); i++)
        if (!text[i].equals(selector.get(i).getCustomName()))
          selector.get(i).setCustomName(text[i]);
      if (selectorProxy != null) selectorProxy.update(selector);
    }

    void render() {
      List<String> rows = results.getOrDefault(type, Collections.emptyList());
      int pages = 10, current = page % pages;
      set(0, "§e§lTOP 100 §7[" + (current + 1) + "/" + pages + "]");
      set(1, "§2§l" + (type.equals("maxstreak") ? "MAX. STREAK" : type.toUpperCase(Locale.ROOT)));
      for (int i = 0; i < 10; i++) {
        int index = current * 10 + i;
        set(
            i + 2,
            index < rows.size()
                ? "§e" + (index + 1) + ". " + rows.get(index)
                : "§e" + (index + 1) + ". §8Sem jogador...");
      }
      if (pageProxy != null) pageProxy.update(lines);
    }

    void set(int index, String text) {
      ArmorStand line = lines.get(index);
      if (!text.equals(line.getCustomName())) line.setCustomName(text);
      if (index == 0) renderSelector();
    }

    void remove() {
      for (ArmorStand line : lines) {
        interactiveIds.remove(line.getEntityId());
        line.remove();
      }
      removeSelector();
      if (pageProxy != null) pageProxy.remove();
    }
  }
}
