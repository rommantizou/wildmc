package br.com.wildmc.duels.scoreboard;

import static org.junit.Assert.*;

import br.com.wildmc.duels.model.DuelsHistory;
import br.com.wildmc.duels.model.DuelsMode;
import java.util.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;

public class DuelsScoreboardTest {
  @Test
  public void defaultsKeepFourteenRowsExactColorsAndIndentation() {
    assertEquals(
        Arrays.asList(
            "",
            "§eGladiator:",
            " §fWins: §a0",
            " §fWinstreak: §a0",
            " §fElo: §a0",
            "",
            "§eDigger:",
            " §fWins: §a0",
            " §fWinstreak: §a0",
            " §fElo: §a0",
            "",
            "§7Jogadores: §b3",
            "",
            "§ewildmc.com.br"),
        DuelsScoreboard.lines(new YamlConfiguration(), 3));
  }

  @Test
  public void modesReadTheirOwnSharedStatsAndPlayerCount() {
    YamlConfiguration data = new YamlConfiguration();
    data.set("stats.duels.gladiator.wins", 17L);
    data.set("stats.duels.gladiator.winstreak", 5L);
    data.set("stats.duels.gladiator.elo", 1400L);
    data.set("stats.duels.digger.wins", 9L);
    data.set("stats.duels.digger.winstreak", 2L);
    data.set("stats.duels.digger.elo", 1700L);
    data.set("stats.hg.hg-wins", 100L);
    List<String> rows = DuelsScoreboard.lines(data, 12);
    assertEquals(" §fWins: §a17", rows.get(2));
    assertEquals(" §fWinstreak: §a5", rows.get(3));
    assertEquals(" §fElo: §a1400", rows.get(4));
    assertEquals(" §fWins: §a9", rows.get(7));
    assertEquals(" §fWinstreak: §a2", rows.get(8));
    assertEquals(" §fElo: §a1700", rows.get(9));
    assertEquals("§7Jogadores: §b12", rows.get(11));
  }

  @Test
  public void otherModeStatisticsAloneDoNotChangeTheDefaultOrCreateHistory() {
    YamlConfiguration data = new YamlConfiguration();
    data.set("stats.duels.boxing.wins", 25);
    String before = data.saveToString();
    List<String> rows = DuelsScoreboard.lines(data, 1);
    assertEquals("§eGladiator:", rows.get(1));
    assertEquals("§eDigger:", rows.get(6));
    assertEquals(before, data.saveToString());
  }

  @Test
  public void allNineModesRenderTheirOwnStatsAfterActualPlayRegistration() {
    YamlConfiguration data = new YamlConfiguration();
    DuelsMode previous = null;
    for (DuelsMode mode : DuelsMode.values()) {
      data.set("stats.duels." + mode.id + ".wins", 10L + mode.ordinal());
      data.set("stats.duels." + mode.id + ".winstreak", 2L + mode.ordinal());
      data.set("stats.duels." + mode.id + ".elo", 1000L + mode.ordinal());
      DuelsHistory.record(data, mode);
      List<String> rows = DuelsScoreboard.lines(data, 3);
      assertEquals(14, rows.size());
      assertEquals("§e" + mode.title + ":", rows.get(1));
      assertEquals(" §fWins: §a" + (10L + mode.ordinal()), rows.get(2));
      assertEquals(" §fWinstreak: §a" + (2L + mode.ordinal()), rows.get(3));
      assertEquals(" §fElo: §a" + (1000L + mode.ordinal()), rows.get(4));
      if (previous != null) assertEquals("§e" + previous.title + ":", rows.get(6));
      previous = mode;
    }
  }
}
