package br.com.wildmc.platform.leaderboard;

import static org.junit.Assert.*;

import java.util.*;
import org.junit.Test;

public class LeaderboardStateTest {
  private final List<LeaderboardState.Category> categories =
      Arrays.asList(
          new LeaderboardState.Category("ranking", "RANKING", "Ranking"),
          new LeaderboardState.Category("kills", "KILLS", "Kills"),
          new LeaderboardState.Category("maxstreak", "MAX. STREAK", "Max. Streak"));

  @Test
  public void oneHundredPositionsSpanTenPagesAndWrapWithoutChangingCategory() {
    LeaderboardState state = new LeaderboardState(categories, 10, 10);
    List<String> rows = new ArrayList<>();
    for (int i = 1; i <= 101; i++) rows.add("Player" + i);
    state.results(Collections.singletonMap("ranking", rows));
    for (int page = 0; page < 10; page++) {
      assertEquals("§e§lTOP 100 §7[" + (page + 1) + "/10]", state.lines().get(0));
      assertEquals("§2§lRANKING", state.lines().get(1));
      for (int row = 0; row < 10; row++) {
        int position = page * 10 + row + 1;
        assertEquals("§e" + position + ". Player" + position, state.lines().get(row + 2));
      }
      state.nextPage();
    }
    assertEquals(0, state.page());
    assertEquals("ranking", state.category());
  }

  @Test
  public void selectorCyclesCategoriesAndResetsOnlyThePage() {
    LeaderboardState state = new LeaderboardState(categories, 10, 10);
    state.nextPage();
    state.nextPage();
    state.nextCategory();
    assertEquals("kills", state.category());
    assertEquals(0, state.page());
    assertEquals("§aKills", state.selector().get(2));
    state.nextCategory();
    assertEquals("maxstreak", state.category());
    assertEquals("§2§lMAX. STREAK", state.lines().get(1));
    state.nextCategory();
    assertEquals("ranking", state.category());
  }

  @Test
  public void missingRowsUseYellowPositionAndEmptyPlayerTextOnEveryPage() {
    LeaderboardState state = new LeaderboardState(categories, 10, 10);
    for (int i = 0; i < 9; i++) state.nextPage();
    assertEquals("§e91. §8Sem jogador...", state.lines().get(2));
    assertEquals("§e100. §8Sem jogador...", state.lines().get(11));
  }

  @Test
  public void refreshingDataCopiesCallerListsAndKeepsCurrentPage() {
    LeaderboardState state = new LeaderboardState(categories, 10, 10);
    List<String> rows = new ArrayList<>(Collections.nCopies(20, "Saved"));
    state.nextPage();
    state.results(Collections.singletonMap("ranking", rows));
    rows.clear();
    assertEquals(1, state.page());
    assertEquals("§e11. Saved", state.lines().get(2));
    state.category("kills");
    assertEquals(0, state.page());
  }

  @Test(expected = IllegalArgumentException.class)
  public void duplicateCategoriesAreRejected() {
    new LeaderboardState(Arrays.asList(categories.get(0), categories.get(0)), 10, 10);
  }

  @Test(expected = IllegalArgumentException.class)
  public void unknownCategoryCannotBreakSelection() {
    new LeaderboardState(categories, 10, 10).category("unknown");
  }
}
