package br.com.wildmc.hg.scoreboard;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.data.PlayerDataService;
import br.com.wildmc.hg.WildHg;
import java.util.*;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.scoreboard.*;

public final class HgScoreboard implements Listener, AutoCloseable {
  private final WildHg plugin;
  private final PlayerDataService data;
  private final Map<UUID, Board> boards = new HashMap<>();

  public HgScoreboard(WildHg plugin) {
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
    Board board = new Board(player.getScoreboard());
    boards.put(player.getUniqueId(), board);
    update(player, board);
  }

  private void update(Player player, Board board) {
    List<String> lines =
        lines(data.get(player.getUniqueId(), "profile"), Bukkit.getOnlinePlayers().size());
    for (int i = 0; i < lines.size(); i++) board.line(i, lines.get(i));
    if (player.getScoreboard() != board.scoreboard) player.setScoreboard(board.scoreboard);
  }

  static List<String> lines(ConfigurationSection profile, int players) {
    return Arrays.asList(
        "",
        "§fWins: §a" + profile.getLong("stats.hg.hg-wins", 0),
        "§fKills: §a" + profile.getLong("stats.hg.hg-kills", 0),
        "",
        "§eScrim:",
        " §fWins: §a" + profile.getLong("stats.hg.scrim-wins", 0),
        " §fKills: §a" + profile.getLong("stats.hg.scrim-kills", 0),
        "",
        "§fCoins: §6" + profile.getLong("stats.hg.coins", 0),
        "§fJogadores: §b" + players,
        "",
        "§ewildmc.com.br");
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
    final Team[] teams = new Team[12];

    Board(Scoreboard previous) {
      this.previous = previous;
      Objective objective = scoreboard.registerNewObjective("hg", "dummy");
      objective.setDisplayName("§2§lHUNGER GAMES");
      objective.setDisplaySlot(DisplaySlot.SIDEBAR);
      for (int i = 0; i < teams.length; i++) {
        String entry = ChatColor.values()[i].toString() + "§r";
        Team team = scoreboard.registerNewTeam("hgline" + i);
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
