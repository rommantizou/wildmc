package br.com.wildmc.hg.scoreboard;

import br.com.wildmc.hg.WildHg;
import br.com.wildmc.shared.ui.scoreboard.SharedScoreboard;
import java.util.*;
import org.bukkit.configuration.ConfigurationSection;

public final class HgScoreboard extends SharedScoreboard {
  public HgScoreboard(WildHg plugin) {
    super(plugin, "hg", "§2§lHUNGER GAMES", HgScoreboard::lines);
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
}
