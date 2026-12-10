package br.com.wildmc.shared.ui.hg.leaderboard;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.platform.entity.*;
import br.com.wildmc.platform.leaderboard.*;
import br.com.wildmc.shared.ui.hg.podium.HgPodium;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class HgLeaderboards implements CommandExecutor, TabCompleter, AutoCloseable {
  private final JavaPlugin plugin;
  private final SharedEntities entities;
  private final HgLeaderboardRepository repository;
  private final HgLeaderboardMode mode;
  private final HgPodium podium;
  private final Map<Integer, Entry> entries = new LinkedHashMap<>();
  private final ExecutorService worker =
      Executors.newSingleThreadExecutor(
          r -> {
            Thread t = new Thread(r, "wild-hg-leaderboards");
            t.setDaemon(true);
            return t;
          });
  private Map<String, List<String>> results = Collections.emptyMap();
  private boolean busy, initialized, pending;
  private volatile boolean closed;
  private boolean clansBusy;

  public HgLeaderboards(JavaPlugin plugin, HgPodium podium) {
    this.plugin = plugin;
    this.podium = podium;
    WildCorePlugin core = (WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core");
    entities = core.services().get(SharedEntities.class);
    repository = new HgLeaderboardRepository(core.database()::openConnection);
    mode = new HgLeaderboardMode(plugin.getConfig().getString("hg-leaderboard-mode", "hg"));
  }

  public void start() {
    plugin.getCommand("whlb").setExecutor(this);
    plugin.getCommand("whlb").setTabCompleter(this);
    if (plugin.getConfig().isConfigurationSection("hg-leaderboards"))
      for (String key :
          plugin.getConfig().getConfigurationSection("hg-leaderboards").getKeys(false)) {
        String path = "hg-leaderboards." + key,
            type = plugin.getConfig().getString(path + ".type", "");
        World world = Bukkit.getWorld(plugin.getConfig().getString(path + ".world", ""));
        if (world == null || !valid(type)) continue;
        try {
          int id = Integer.parseInt(key);
          entries.put(
              id,
              new Entry(
                  type,
                  new Location(
                      world,
                      plugin.getConfig().getDouble(path + ".x"),
                      plugin.getConfig().getDouble(path + ".y"),
                      plugin.getConfig().getDouble(path + ".z"))));
        } catch (NumberFormatException ignored) {
        }
      }
    Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 1L, 600L);
    Bukkit.getScheduler().runTaskTimer(plugin, this::refreshClans, 40L, 40L);
  }

  private void refreshClans() {
    if (closed || clansBusy) return;
    clansBusy = true;
    worker.execute(() -> {
      try {
        List<String> clans = repository.readClans();
        HgLeaderboardRepository.XpRanking xp = repository.readHgXp();
        if (!closed && plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> {
          clansBusy = false;
          if (closed) return;
          results = new HashMap<>(results);
          boolean changed = !xp.lines.equals(results.get("hg.xp"));
          results.put("hg.xp", xp.lines);
          results.put("hg.clans", clans);
          results.put("scrim.clans", clans);
          if (changed) podium.update(xp.players);
          for (Entry entry : entries.values()) if (entry.type.equals("clans") || entry.type.equals("xp")) entry.render();
        });
      } catch (SQLException error) {
        if (!closed && plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> clansBusy = false);
      }
    });
  }

  private boolean valid(String type) {
    return type.equals("selector") || HgLeaderboardRepository.TYPES.contains(type);
  }

  private final class Entry implements AutoCloseable {
    final String type;
    final LeaderboardDisplay board;
    final Hologram selector;

    Entry(String type, Location at) {
      this.type = type;
      if (type.equals("selector")) {
        board = null;
        List<TextLine> lines = new ArrayList<>();
        List<String> labels = mode.lines();
        for (int i = 0; i < labels.size(); i++)
          lines.add(new TextLine(-i * .3, labels.get(i), false));
        selector =
            entities.hologram(
                plugin,
                at,
                lines,
                (player, line) -> {
                  mode.next();
                  plugin.getConfig().set("hg-leaderboard-mode", mode.id());
                  plugin.saveConfig();
                  for (Entry entry : entries.values()) {
                    if (entry.board != null) entry.board.category(mode.id());
                    entry.render();
                  }
                  player.playSound(player.getLocation(), Sound.WOOD_CLICK, 1, 1);
                });
      } else {
        selector = null;
        List<LeaderboardState.Category> categories =
            Arrays.asList(
                new LeaderboardState.Category("hg", title(type, "HG"), "HG Mix"),
                new LeaderboardState.Category("scrim", title(type, "SCRIM"), "Scrim"));
        board =
            new LeaderboardDisplay(
                entities, plugin, at, categories, mode.id(), 10, 10, ignored -> {});
      }
      render();
    }

    void render() {
      if (board != null) {
        Map<String, List<String>> values = new HashMap<>();
        for (String m : Arrays.asList("hg", "scrim"))
          values.put(m, results.getOrDefault(m + "." + type, Collections.emptyList()));
        board.results(values);
      } else {
        List<String> labels = mode.lines();
        for (int i = 0; i < labels.size(); i++) selector.text(i, labels.get(i));
      }
    }

    @Override
    public void close() {
      if (board != null) board.close();
      if (selector != null) selector.close();
    }
  }

  private String title(String type, String prefix) {
    return type.equals("clans") ? "CLANS" : prefix + " " + type.toUpperCase(Locale.ROOT);
  }

  public void refreshNow() {
    refresh();
  }

  private void refresh() {
    if (closed) return;
    if (busy) {
      pending = true;
      return;
    }
    busy = true;
    worker.execute(
        () -> {
          try {
            if (!initialized) {
              repository.initialize();
              initialized = true;
            }
            Map<String, List<String>> loaded = repository.readTop();
            List<HgTopPlayer> topPlayers = repository.podium();
            if (!closed && plugin.isEnabled())
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      () -> {
                        if (closed) return;
                        busy = false;
                        results = loaded;
                        podium.update(topPlayers);
                        for (Entry entry : entries.values()) entry.render();
                        if (pending) {
                          pending = false;
                          refresh();
                        }
                      });
          } catch (SQLException | RuntimeException exception) {
            if (!closed && plugin.isEnabled()) {
              plugin
                  .getLogger()
                  .warning(
                      "Falha ao consultar rankings do HG: " + exception.getClass().getSimpleName());
              Bukkit.getScheduler().runTask(plugin, () -> busy = false);
            }
          }
        });
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!sender.hasPermission("wild.hg.leaderboard")) {
      sender.sendMessage("§cEsse comando não existe.");
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("list")) {
      if (entries.isEmpty()) sender.sendMessage("§7Nenhuma leaderboard posicionada.");
      entries.forEach((id, entry) -> sender.sendMessage("§e#" + id + " §f" + entry.type));
      return true;
    }
    if (args.length == 2 && args[0].equalsIgnoreCase("remove")) {
      try {
        int id = Integer.parseInt(args[1]);
        Entry entry = entries.get(id);
        if (entry == null) {
          sender.sendMessage("§cID inexistente.");
          return true;
        }
        plugin.getConfig().set("hg-leaderboards." + id, null);
        plugin.saveConfig();
        entries.remove(id);
        entry.close();
        sender.sendMessage("§aLeaderboard removida.");
      } catch (NumberFormatException exception) {
        sender.sendMessage("§cID inválido.");
      }
      return true;
    }
    if (args.length == 2 && args[0].equalsIgnoreCase("set")) {
      if (!(sender instanceof Player)) {
        sender.sendMessage("Use este comando dentro do jogo.");
        return true;
      }
      String type = args[1].toLowerCase(Locale.ROOT);
      if (type.startsWith("hg-")) type = type.substring(3);
      if (!valid(type)) {
        help(sender);
        return true;
      }
      for (Entry entry : entries.values())
        if (entry.type.equals(type)) {
          sender.sendMessage("§cEsse holograma já existe. Consulte /whlb list.");
          return true;
        }
      int id = Math.max(1, plugin.getConfig().getInt("hg-leaderboard-next-id", 1));
      while (plugin.getConfig().contains("hg-leaderboards." + id)) id++;
      Location at =
          ((Player) sender).getLocation().clone().add(0, type.equals("selector") ? 1 : 2.8, 0);
      Entry entry = new Entry(type, at);
      String path = "hg-leaderboards." + id;
      plugin.getConfig().set(path + ".type", type);
      plugin.getConfig().set(path + ".world", at.getWorld().getName());
      plugin.getConfig().set(path + ".x", at.getX());
      plugin.getConfig().set(path + ".y", at.getY());
      plugin.getConfig().set(path + ".z", at.getZ());
      plugin.getConfig().set("hg-leaderboard-next-id", id + 1);
      plugin.saveConfig();
      entries.put(id, entry);
      sender.sendMessage("§aHolograma criado! ID: §f" + id);
      return true;
    }
    help(sender);
    return true;
  }

  private void help(CommandSender sender) {
    sender.sendMessage(
        "§e/whlb set <clans|xp|kills|wins|selector> §7| §e/whlb remove <id> §7| §e/whlb list");
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    if (!sender.hasPermission("wild.hg.leaderboard") || args.length == 0)
      return Collections.emptyList();
    List<String> values = new ArrayList<>();
    if (args.length == 1) values.addAll(Arrays.asList("set", "remove", "list"));
    else if (args.length == 2 && args[0].equalsIgnoreCase("set")) {
      values.addAll(HgLeaderboardRepository.TYPES);
      values.add("selector");
    } else if (args.length == 2 && args[0].equalsIgnoreCase("remove"))
      for (Integer id : entries.keySet()) values.add(id.toString());
    values.removeIf(value -> !value.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT)));
    return values;
  }

  @Override
  public void close() {
    closed = true;
    worker.shutdown();
    for (Entry entry : entries.values()) entry.close();
    entries.clear();
  }
}
