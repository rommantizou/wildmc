package br.com.wildmc.academy.leaderboard;

import br.com.wildmc.academy.WildAcademy;
import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.platform.entity.SharedEntities;
import br.com.wildmc.platform.leaderboard.*;
import java.sql.SQLException;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.ChunkLoadEvent;

public final class AcademyLeaderboards implements Listener, CommandExecutor, TabCompleter {
  private final WildAcademy plugin;
  private final SharedEntities entities;
  private final AcademyLeaderboardRepository repository;
  private final Map<Integer, LeaderboardDisplay> boards = new LinkedHashMap<>();
  private final Set<UUID> stale = new HashSet<>();
  private Map<String, List<String>> results = Collections.emptyMap();
  private boolean busy;
  private final List<LeaderboardState.Category> categories =
      Arrays.asList(
          new LeaderboardState.Category("ranking", "RANKING", "Ranking"),
          new LeaderboardState.Category("kills", "KILLS", "Kills"),
          new LeaderboardState.Category("maxstreak", "MAX. STREAK", "Max. Streak"));

  public AcademyLeaderboards(WildAcademy plugin) throws SQLException {
    this.plugin = plugin;
    WildCorePlugin core = (WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core");
    entities = core.services().get(SharedEntities.class);
    repository = new AcademyLeaderboardRepository(core.database());
    repository.initialize();
    for (String id : plugin.getConfig().getStringList("leaderboard-entities")) {
      try {
        stale.add(UUID.fromString(id));
      } catch (IllegalArgumentException ignored) {
      }
    }
    for (World world : Bukkit.getWorlds())
      for (org.bukkit.entity.Entity entity : world.getEntities())
        if (stale.remove(entity.getUniqueId())) entity.remove();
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
          if (!valid(type)) continue;
          Location at =
              new Location(
                  world,
                  plugin.getConfig().getDouble(path + ".x"),
                  plugin.getConfig().getDouble(path + ".y"),
                  plugin.getConfig().getDouble(path + ".z"));
          LeaderboardDisplay display = create(id, type, at);
          boards.put(id, display);
          if (plugin.getConfig().contains(path + ".selector.x")) {
            World selectorWorld =
                Bukkit.getWorld(
                    plugin.getConfig().getString(path + ".selector.world", world.getName()));
            if (selectorWorld != null)
              display.moveSelector(
                  new Location(
                      selectorWorld,
                      plugin.getConfig().getDouble(path + ".selector.x"),
                      plugin.getConfig().getDouble(path + ".selector.y"),
                      plugin.getConfig().getDouble(path + ".selector.z")));
          }
        } catch (NumberFormatException ignored) {
        }
      }
    persistEntities();
    for (Player player : Bukkit.getOnlinePlayers()) record(player, 0);
    Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 1L, 600L);
  }

  private boolean valid(String type) {
    return Arrays.asList("ranking", "kills", "maxstreak").contains(type);
  }

  private LeaderboardDisplay create(int id, String type, Location at) {
    LeaderboardDisplay display =
        new LeaderboardDisplay(
            entities,
            plugin,
            at,
            categories,
            type,
            10,
            10,
            selected -> {
              plugin.getConfig().set("leaderboards." + id + ".type", selected);
              plugin.saveConfig();
            });
    display.results(results);
    return display;
  }

  private void record(Player player, long streak) {
    UUID id = player.getUniqueId();
    String name = player.getName();
    plugin.executeDatabase(
        () -> {
          try {
            repository.record(id, name, streak);
          } catch (SQLException exception) {
            plugin.getLogger().warning("Falha ao atualizar nome e recorde da leaderboard.");
          }
        });
  }

  public void streak(Player player, long value) {
    record(player, value);
  }

  public void addXp(Player player, long amount) {
    UUID id = player.getUniqueId();
    String name = player.getName();
    plugin.executeDatabase(
        () -> {
          try {
            repository.addXp(id, name, amount);
          } catch (SQLException exception) {
            plugin.getLogger().warning("Falha ao salvar XP do Academy.");
          }
        });
  }

  @EventHandler
  public void join(PlayerJoinEvent event) {
    record(event.getPlayer(), 0);
  }

  @EventHandler
  public void chunk(ChunkLoadEvent event) {
    if (stale.isEmpty()) return;
    boolean changed = false;
    for (org.bukkit.entity.Entity entity : event.getChunk().getEntities())
      if (stale.remove(entity.getUniqueId())) {
        entity.remove();
        changed = true;
      }
    if (changed) persistEntities();
  }

  private void refresh() {
    if (busy) return;
    busy = true;
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            () -> {
              try {
                Map<String, List<String>> loaded = repository.readTop();
                if (!plugin.isEnabled()) return;
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        () -> {
                          busy = false;
                          results = loaded;
                          for (LeaderboardDisplay board : boards.values()) board.results(results);
                        });
              } catch (SQLException exception) {
                if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> busy = false);
                plugin.getLogger().warning("Falha ao consultar leaderboards do Academy.");
              }
            });
  }

  private void persistEntities() {
    List<String> ids = new ArrayList<>();
    for (UUID id : stale) ids.add(id.toString());
    plugin.getConfig().set("leaderboard-entities", ids);
    plugin.saveConfig();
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
        LeaderboardDisplay board = boards.get(id);
        if (board == null) {
          sender.sendMessage("§cLeaderboard não encontrada.");
          return true;
        }
        board.removeSelector();
        plugin.getConfig().set("leaderboards." + id + ".selector", null);
        persistEntities();
        sender.sendMessage("§aSeletor removido. A leaderboard foi mantida.");
      } catch (NumberFormatException exception) {
        sender.sendMessage("§cID inválido.");
      }
      return true;
    }
    if (args.length == 2 && args[0].equalsIgnoreCase("selector") && sender instanceof Player) {
      try {
        int id = Integer.parseInt(args[1]);
        LeaderboardDisplay board = boards.get(id);
        if (board == null) {
          sender.sendMessage("§cLeaderboard não encontrada.");
          return true;
        }
        Location at = ((Player) sender).getLocation().clone().add(0, 1, 0);
        board.moveSelector(at);
        String path = "leaderboards." + id + ".selector";
        plugin.getConfig().set(path + ".world", at.getWorld().getName());
        plugin.getConfig().set(path + ".x", at.getX());
        plugin.getConfig().set(path + ".y", at.getY());
        plugin.getConfig().set(path + ".z", at.getZ());
        persistEntities();
        sender.sendMessage("§aSeletor posicionado para o ID " + id);
      } catch (NumberFormatException exception) {
        sender.sendMessage("§cID inválido.");
      }
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("set")) {
      if (!(sender instanceof Player)) {
        sender.sendMessage("Use este comando dentro do jogo.");
        return true;
      }
      if (!boards.isEmpty()) {
        sender.sendMessage("§cJá existe uma leaderboard. Use /walb list para consultar o ID.");
        return true;
      }
      int id = Math.max(1, plugin.getConfig().getInt("leaderboard-next-id", 1));
      while (boards.containsKey(id)) id++;
      Location at = ((Player) sender).getLocation().clone().add(0, 2.8, 0);
      boards.put(id, create(id, "ranking", at));
      String path = "leaderboards." + id;
      plugin.getConfig().set(path + ".type", "ranking");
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
      try {
        int id = Integer.parseInt(args[1]);
        LeaderboardDisplay board = boards.remove(id);
        if (board == null) {
          sender.sendMessage("§cLeaderboard não encontrada.");
          return true;
        }
        board.close();
        plugin.getConfig().set("leaderboards." + id, null);
        persistEntities();
        sender.sendMessage("§aLeaderboard removida.");
      } catch (NumberFormatException exception) {
        sender.sendMessage("§cID inválido.");
      }
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("list")) {
      for (Map.Entry<Integer, LeaderboardDisplay> entry : boards.entrySet())
        sender.sendMessage("§e#" + entry.getKey() + " §f" + entry.getValue().category());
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
    if (args.length > 0)
      for (String value : values)
        if (value.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT))) matches.add(value);
    return matches;
  }
}
