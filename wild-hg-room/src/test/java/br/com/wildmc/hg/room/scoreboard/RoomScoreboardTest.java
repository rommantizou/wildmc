package br.com.wildmc.hg.room.scoreboard;

import static org.junit.Assert.*;

import br.com.wildmc.hg.room.match.MatchState;
import java.util.Arrays;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;

public class RoomScoreboardTest {
  @Test
  public void runningRoundUsesRequestedLayoutAndTwoMinuteCountdown() {
    YamlConfiguration profile = new YamlConfiguration();
    profile.set("hg.kit-1", "Kit A");
    profile.set("hg.kit-2", "Kit B");
    assertEquals(
        Arrays.asList(
            "§fInvencível por: §72:00", "§fJogadores: §712/80", "",
            "§fKit 1: §6Kit A", "§fKit 2: §6Kit B", "",
            "§fSala: §a#3", "", "§ewildmc.com.br"),
        RoomScoreboard.lines(profile, 12, 80, MatchState.Phase.RUNNING, 120, 3));
    assertEquals("§fInvencível por: §70:09",
        RoomScoreboard.lines(profile, 12, 80, MatchState.Phase.RUNNING, 9, 3).get(0));
  }

  @Test
  public void unsetKitsUsePlaceholderAndWaitingKeepsItsOwnLayout() {
    YamlConfiguration profile = new YamlConfiguration();
    assertEquals("§fKit 1: §6Nenhum",
        RoomScoreboard.lines(profile, 2, 80, MatchState.Phase.RUNNING, 120, 1).get(3));
    assertEquals("§fIniciando em: §73:00",
        RoomScoreboard.lines(profile, 2, 80, MatchState.Phase.WAITING, 0, 1).get(1));
  }
}
