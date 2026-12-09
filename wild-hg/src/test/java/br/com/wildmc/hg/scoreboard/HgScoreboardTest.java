package br.com.wildmc.hg.scoreboard;

import static org.junit.Assert.*;

import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;

public class HgScoreboardTest {
  @Test
  public void defaultsKeepBlankLinesColorsAndScrimIndentation() {
    List<String> lines = HgScoreboard.lines(new YamlConfiguration(), 3);
    assertEquals(12, lines.size());
    assertEquals("", lines.get(0));
    assertEquals("§fWins: §a0", lines.get(1));
    assertEquals("§fKills: §a0", lines.get(2));
    assertEquals("§eScrim:", lines.get(4));
    assertEquals(" §fWins: §a0", lines.get(5));
    assertEquals(" §fKills: §a0", lines.get(6));
    assertEquals("§fCoins: §60", lines.get(8));
    assertEquals("§fJogadores: §b3", lines.get(9));
    assertEquals("§ewildmc.com.br", lines.get(11));
  }

  @Test
  public void readsSharedProfileStatsWithoutMixingHgAndScrim() {
    YamlConfiguration profile = new YamlConfiguration();
    profile.set("stats.hg.hg-wins", 7L);
    profile.set("stats.hg.hg-kills", 123L);
    profile.set("stats.hg.scrim-wins", 2L);
    profile.set("stats.hg.scrim-kills", 81L);
    profile.set("stats.hg.coins", 12345678901L);
    List<String> lines = HgScoreboard.lines(profile, 11);
    assertEquals("§fWins: §a7", lines.get(1));
    assertEquals("§fKills: §a123", lines.get(2));
    assertEquals(" §fWins: §a2", lines.get(5));
    assertEquals(" §fKills: §a81", lines.get(6));
    assertEquals("§fCoins: §612345678901", lines.get(8));
    assertEquals("§fJogadores: §b11", lines.get(9));
  }
}
