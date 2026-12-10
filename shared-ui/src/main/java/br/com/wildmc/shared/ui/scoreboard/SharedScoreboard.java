package br.com.wildmc.shared.ui.scoreboard;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.data.PlayerDataService;
import java.util.*;
import java.util.function.BiFunction;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.*;

public class SharedScoreboard implements Listener, AutoCloseable {
  private final JavaPlugin plugin;
  private final PlayerDataService data;
  private final String id, title;
  private final BiFunction<ConfigurationSection, Integer, List<String>> formatter;
  private final Map<UUID, Board> boards = new HashMap<>();

  public SharedScoreboard(
      JavaPlugin plugin,
      String id,
      String title,
      BiFunction<ConfigurationSection, Integer, List<String>> formatter) {
    this.id = id;
    this.title = title;
    this.formatter = formatter;
    this.plugin = plugin;
    data =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(PlayerDataService.class);
  }

  public void start() {
    Bukkit.getPluginManager().registerEvents(this, plugin);
    for (Player player : Bukkit.getOnlinePlayers()) attach(player);
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              for (Player player : Bukkit.getOnlinePlayers()) {
                if (!boards.containsKey(player.getUniqueId())) attach(player);
                update(player, boards.get(player.getUniqueId()));
              }
            },
            1L,
            20L);
  }

  private void attach(Player player) {
    Board board =
        new Board(
            player.getScoreboard(),
            id,
            title,
            formatter.apply(data.get(player.getUniqueId(), "profile"), 0).size());
    boards.put(player.getUniqueId(), board);
    update(player, board);
  }

  protected boolean applies(Player player) { return true; }

  private void update(Player player, Board board) {
    if (!applies(player)) return;
    List<String> lines =
        formatter.apply(
            data.get(player.getUniqueId(), "profile"), Bukkit.getOnlinePlayers().size());
    if (board.teams.length != lines.size()) {
      board = new Board(board.previous, id, title, lines.size());
      boards.put(player.getUniqueId(), board);
    }
    for (int i = 0; i < lines.size(); i++) board.line(i, lines.get(i));
    if (player.getScoreboard() != board.scoreboard) player.setScoreboard(board.scoreboard);
  }

  @EventHandler
  public void join(PlayerJoinEvent event) {
    attach(event.getPlayer());
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    boards.remove(event.getPlayer().getUniqueId());
  }

  @Override
  public void close() {
    for (Player player : Bukkit.getOnlinePlayers()) {
      Board board = boards.get(player.getUniqueId());
      if (board != null && player.getScoreboard() == board.scoreboard)
        player.setScoreboard(board.previous);
    }
    boards.clear();
  }

  private static final class Board {
    final Scoreboard previous;
    final Scoreboard scoreboard = Bukkit.getScoreboardManager().getNewScoreboard();
    final Team[] teams;

    Board(Scoreboard previous, String id, String title, int count) {
      if (count < 1 || count > 15)
        throw new IllegalArgumentException("Scoreboard deve ter entre 1 e 15 linhas.");
      teams = new Team[count];
      this.previous = previous;
      Objective objective = scoreboard.registerNewObjective(id, "dummy");
      objective.setDisplayName(title);
      objective.setDisplaySlot(DisplaySlot.SIDEBAR);
      for (int i = 0; i < teams.length; i++) {
        String entry = ChatColor.values()[i].toString() + "§r";
        Team team = scoreboard.registerNewTeam(id + "line" + i);
        team.addEntry(entry);
        objective.getScore(entry).setScore(teams.length - i);
        teams[i] = team;
      }
    }

    void line(int index, String text) {
      int cut = Math.min(16, text.length());
      if (cut > 0 && text.charAt(cut - 1) == '§') cut--;
      String prefix = text.substring(0, cut);
      String suffix =
          cut < text.length() ? ChatColor.getLastColors(prefix) + text.substring(cut) : "";
      if (suffix.length() > 16) suffix = suffix.substring(0, 16);
      if (suffix.endsWith("§")) suffix = suffix.substring(0, suffix.length() - 1);
      Team team = teams[index];
      if (!team.getPrefix().equals(prefix)) team.setPrefix(prefix);
      if (!team.getSuffix().equals(suffix)) team.setSuffix(suffix);
    }
  }
}
