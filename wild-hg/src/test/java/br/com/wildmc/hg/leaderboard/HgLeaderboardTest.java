package br.com.wildmc.shared.ui.hg.leaderboard;

import static org.junit.Assert.*;

import java.util.*;
import org.junit.Test;

public class HgLeaderboardTest {
  @Test
  public void podiumKeepsIdentityAndSkinWithTheThreeHighestXpValues() {
    HgLeaderboardRepository.Top top = new HgLeaderboardRepository.Top();
    UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
    top.add("Third", 10, c, "state-version: 1\ninitial:\n  value: initial\n  signature: signed\n");
    top.add(
        "First",
        100,
        a,
        "initial:\n"
            + "  value: old\n"
            + "  signature: signed\n"
            + "custom:\n"
            + "  value: chosen\n"
            + "  signature: signed\n");
    top.add("Second", 50, b, null);
    top.add("Fourth", 1, UUID.randomUUID(), null);
    top.add("Zero", 0, UUID.randomUUID(), null);
    List<HgTopPlayer> podium = top.players();
    assertEquals(3, podium.size());
    assertEquals(a, podium.get(0).id);
    assertEquals(100, podium.get(0).xp);
    assertEquals("chosen", podium.get(0).skin.value);
    assertEquals(b, podium.get(1).id);
    assertNull(podium.get(1).skin);
    assertEquals(c, podium.get(2).id);
    assertEquals("initial", podium.get(2).skin.value);
  }

  @Test
  public void malformedOrMissingSkinsDoNotRemovePlayersAndEmptyPositionsStayEmpty() {
    HgLeaderboardRepository.Top top = new HgLeaderboardRepository.Top();
    assertTrue(top.players().isEmpty());
    top.add("WithoutSkin", 4, UUID.randomUUID(), "invalid: [");
    assertEquals(1, top.players().size());
    assertNull(top.players().get(0).skin);
    top.add("Legacy", 5, UUID.randomUUID(), "value: legacy\nsignature: signed\n");
    assertEquals("legacy", top.players().get(0).skin.value);
  }

  @Test
  public void modeSwitchRestoresActiveColorAndKeepsExactlyOneChoiceSelected() {
    HgLeaderboardMode mode = new HgLeaderboardMode("hg");
    assertEquals(
        Arrays.asList("§2§lSELECIONAR MODO:", "§aHG Mix", "§7Scrim", "§eClique para alterar!"),
        mode.lines());
    mode.next();
    assertEquals("scrim", mode.id());
    assertEquals("§7HG Mix", mode.lines().get(1));
    assertEquals("§aScrim", mode.lines().get(2));
    mode.next();
    assertEquals("hg", mode.id());
    assertEquals("scrim", new HgLeaderboardMode("scrim").id());
  }

  @Test
  public void topKeepsOnlyOneHundredBestRowsRegardlessOfInsertionOrder() {
    HgLeaderboardRepository.Top top = new HgLeaderboardRepository.Top();
    for (int i = 1; i <= 150; i++) top.add(String.format(Locale.ROOT, "Player%03d", i), i);
    List<String> rows = top.lines();
    assertEquals(100, rows.size());
    assertEquals("§7Player150 §7- §e150", rows.get(0));
    assertEquals("§7Player051 §7- §e51", rows.get(99));
  }

  @Test
  public void tiedScoresUseNamesAndEmptyOrNonpositiveRowsDoNotFillTheRanking() {
    HgLeaderboardRepository.Top top = new HgLeaderboardRepository.Top();
    top.add("Zed", 10);
    top.add("Alice", 10);
    top.add("Empty", 0);
    top.add("Negative", -1);
    top.add("", 20);
    top.add(null, 20);
    assertEquals(Arrays.asList("§7Alice §7- §e10", "§7Zed §7- §e10"), top.lines());
  }
}
