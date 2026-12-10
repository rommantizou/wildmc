package br.com.wildmc.hg.room.match;

import static org.junit.Assert.*;

import java.util.*;
import org.junit.Test;

public class MatchStateTest {
  @Test
  public void finishedRoundCanResetWithoutKeepingWinnerOrCombatFlags() {
    MatchState state = new MatchState();
    UUID first = UUID.randomUUID(), second = UUID.randomUUID();
    assertFalse(state.reset());
    state.start(Arrays.asList(first, second));
    assertFalse(state.reset());
    state.eliminate(second);
    assertEquals(first, state.winner());
    assertTrue(state.reset());
    assertEquals(MatchState.Phase.WAITING, state.phase());
    assertNull(state.winner());
    assertFalse(state.alive(first));
    assertFalse(state.allowsDamage(true));
    assertFalse(state.allowsDamage(false));
    assertTrue(state.start(Collections.singleton(second)));
    assertEquals(second, state.winner());
  }

  @Test
  public void emptyRoomCannotStartAndSinglePlayerWinsImmediately() {
    MatchState state = new MatchState();
    assertFalse(state.start(Collections.emptyList()));
    assertEquals(MatchState.Phase.WAITING, state.phase());
    UUID player = UUID.randomUUID();
    assertTrue(state.start(Collections.singleton(player)));
    assertEquals(MatchState.Phase.FINISHED, state.phase());
    assertEquals(player, state.winner());
    assertFalse(state.start(Collections.singleton(player)));
    assertFalse(state.allowsDamage(true));
    assertFalse(state.allowsDamage(false));
  }

  @Test
  public void deathOrDisconnectEliminatesOnlyOnceAndLastPlayerWins() {
    MatchState state = new MatchState();
    UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
    state.start(Arrays.asList(a, b, c));
    assertTrue(state.eliminate(a));
    assertFalse(state.eliminate(a));
    assertEquals(MatchState.Phase.RUNNING, state.phase());
    assertTrue(state.eliminate(b));
    assertEquals(c, state.winner());
    assertFalse(state.eliminate(c));
  }

  @Test
  public void damageAndPvpAreIndependentAndToggleBothWays() {
    MatchState state = new MatchState();
    assertFalse(state.allowsDamage(false));
    assertFalse(state.allowsDamage(true));
    state.toggleDamage();
    assertTrue(state.allowsDamage(false));
    assertFalse(state.allowsDamage(true));
    state.togglePvp();
    state.toggleDamage();
    assertFalse(state.allowsDamage(false));
    assertTrue(state.allowsDamage(true));
    state.togglePvp();
    assertFalse(state.allowsDamage(true));
    state.start(Arrays.asList(UUID.randomUUID(), UUID.randomUUID()));
    assertFalse(state.allowsDamage(false));
    assertFalse(state.allowsDamage(true));
  }

  @Test
  public void invincibilityLastsTwoMinutesAndRespectsCombatFlagsAfterwards() {
    java.util.concurrent.atomic.AtomicLong clock = new java.util.concurrent.atomic.AtomicLong(1000);
    MatchState state = new MatchState(clock::get);
    UUID a = UUID.randomUUID(), b = UUID.randomUUID();
    state.start(Arrays.asList(a, b));
    assertEquals(120, state.invincibilitySeconds());
    assertEquals(2, state.aliveCount());
    clock.addAndGet(119001);
    assertEquals(1, state.invincibilitySeconds());
    assertFalse(state.allowsDamage(true));
    assertFalse(state.allowsDamage(false));
    clock.addAndGet(999);
    assertEquals(0, state.invincibilitySeconds());
    assertTrue(state.allowsDamage(true));
    assertTrue(state.allowsDamage(false));
    state.togglePvp();
    assertFalse(state.allowsDamage(true));
    assertTrue(state.allowsDamage(false));
    state.eliminate(b);
    state.reset();
    state.start(Arrays.asList(a, b));
    assertEquals(120, state.invincibilitySeconds());
  }
}
