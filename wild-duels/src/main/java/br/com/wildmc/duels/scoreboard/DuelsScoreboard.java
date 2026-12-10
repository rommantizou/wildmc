package br.com.wildmc.duels.scoreboard;

import br.com.wildmc.duels.WildDuels;
import br.com.wildmc.duels.model.DuelsHistory;
import br.com.wildmc.duels.model.DuelsMode;
import br.com.wildmc.shared.ui.scoreboard.SharedScoreboard;
import java.util.*;
import org.bukkit.configuration.ConfigurationSection;

public final class DuelsScoreboard extends SharedScoreboard {
  public DuelsScoreboard(WildDuels plugin) {
    super(plugin, "duels", "§2§lDUELS", DuelsScoreboard::lines);
  }


  static List<String> lines(ConfigurationSection profile, int players) {
    List<String> lines = new ArrayList<>();
    for (DuelsMode mode : DuelsHistory.displayed(profile)) {
      String path = "stats.duels." + mode.id + ".";
      lines.add("");
      lines.add("§e" + mode.title + ":");
      lines.add(" §fWins: §a" + profile.getLong(path + "wins", 0));
      lines.add(" §fWinstreak: §a" + profile.getLong(path + "winstreak", 0));
      lines.add(" §fElo: §a" + profile.getLong(path + "elo", 0));
    }
    lines.addAll(Arrays.asList("", "§fJogadores: §b" + players, "", "§ewildmc.com.br"));
    return lines;
  }
}
