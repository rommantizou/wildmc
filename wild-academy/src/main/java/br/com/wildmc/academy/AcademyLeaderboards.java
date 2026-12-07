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
  private int page;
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
    for (Player player : Bukkit.getOnlinePlayers()) record(player, 0);
    Bukkit.getScheduler().runTaskTimer(plugin, () -> refresh(), 1L, 600L);
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              page++;
              for (Board board : boards.values()) board.render();
            },
            200L,
            200L);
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

  @EventHandler
  public void interact(PlayerInteractEntityEvent event) {
    if (select(event.getPlayer(), event.getRightClicked())) event.setCancelled(true);
  }

  @EventHandler
  public void hit(org.bukkit.event.entity.EntityDamageByEntityEvent event) {
    if (event.getDamager() instanceof Player
        && select((Player) event.getDamager(), event.getEntity())) event.setCancelled(true);
  }

  private boolean select(Player player, Entity entity) {
    for (Map.Entry<Integer, Board> entry : boards.entrySet()) {
      Board board = entry.getValue();
      if (!board.selector.contains(entity)) continue;
      if (player.getLocation().distanceSquared(entity.getLocation()) > 36) return true;
      long now = System.currentTimeMillis();
      if (now - clicks.getOrDefault(player.getUniqueId(), 0L) < 350) return true;
      clicks.put(player.getUniqueId(), now);
      board.type =
          board.type.equals("ranking")
              ? "kills"
              : board.type.equals("kills") ? "maxstreak" : "ranking";
      player.playSound(player.getLocation(), Sound.WOOD_CLICK, 1.0f, 1.0f);
      plugin.getConfig().set("leaderboards." + entry.getKey() + ".type", board.type);
      plugin.saveConfig();
      board.render();
      return true;
    }
    return false;
  }

  @EventHandler
  public void join(PlayerJoinEvent event) {
    record(event.getPlayer(), 0);
  }

  @EventHandler
  public void chunk(org.bukkit.event.world.ChunkLoadEvent event) {
    for (Entity e : event.getChunk().getEntities()) if (stale.remove(e.getUniqueId())) e.remove();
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
    if (event.getPlugin() == plugin) for (Board board : boards.values()) board.remove();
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
        for (ArmorStand line : board.selector) line.remove();
        board.selector.clear();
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

  private final class Board {
    String type;
    final List<ArmorStand> lines = new ArrayList<>();
    final List<ArmorStand> selector = new ArrayList<>();

    Board(String type, Location at) {
      this.type = type;
      for (int i = 0; i < 12; i++) {
        ArmorStand line =
            at.getWorld().spawn(at.clone().subtract(0, i * 0.25, 0), ArmorStand.class);
        line.setVisible(false);
        line.setGravity(false);
        line.setSmall(true);
        line.setMarker(true);
        line.setCustomNameVisible(true);
        lines.add(line);
      }
      render();
    }

    void moveSelector(Location at) {
      for (ArmorStand line : selector) line.remove();
      selector.clear();
      for (int i = 0; i < 5; i++) {
        ArmorStand line = at.getWorld().spawn(at.clone().subtract(0, i * 0.3, 0), ArmorStand.class);
        line.setVisible(false);
        line.setGravity(false);
        line.setSmall(true);
        line.setCustomNameVisible(true);
        selector.add(line);
      }
      renderSelector();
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
    }

    void set(int index, String text) {
      ArmorStand line = lines.get(index);
      if (!text.equals(line.getCustomName())) line.setCustomName(text);
      if (index == 0) renderSelector();
    }

    void remove() {
      for (ArmorStand line : lines) line.remove();
      for (ArmorStand line : selector) line.remove();
    }
  }
}
