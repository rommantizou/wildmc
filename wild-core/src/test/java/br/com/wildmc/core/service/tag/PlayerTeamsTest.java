package br.com.wildmc.core.service.tag;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.util.Collections;
import java.util.UUID;
import org.bukkit.scoreboard.*;
import org.junit.Test;

public class PlayerTeamsTest {
  private final UUID player = UUID.fromString("12345678-1234-1234-1234-123456789012");

  @Test
  public void prioritiesSortBeforePlayerIdentityAndFitLegacyLimit() {
    String staff = PlayerTeams.name(player, 0),
        creator = PlayerTeams.name(player, 4),
        event = PlayerTeams.name(player, 11);
    assertEquals(16, staff.length());
    assertTrue(staff.compareTo(creator) < 0);
    assertTrue(creator.compareTo(event) < 0);
    assertTrue(event.compareTo(PlayerTeams.name(player, 21)) < 0);
    assertTrue(PlayerTeams.name(player, 21).compareTo(PlayerTeams.name(player, 26)) < 0);
  }

  @Test
  public void unchangedAppearanceDoesNotSendRedundantTeamUpdatesOrScanTeams() {
    Scoreboard board = mock(Scoreboard.class);
    Team team = mock(Team.class);
    String name = PlayerTeams.name(player, 0);
    when(board.getEntryTeam("Player")).thenReturn(team);
    when(board.getTeam(name)).thenReturn(team);
    when(team.getName()).thenReturn(name);
    when(team.getPrefix()).thenReturn("§4§lADMIN §4");
    when(team.getSuffix()).thenReturn("");
    when(team.hasEntry("Player")).thenReturn(true);
    PlayerTeams.sync(board, player, "Player", 0, "§4§lADMIN §4", "");
    verify(team, never()).setPrefix(anyString());
    verify(team, never()).setSuffix(anyString());
    verify(team, never()).addEntry(anyString());
    verify(board, never()).getTeams();
  }

  @Test
  public void changingTagRemovesOnlyOldOwnedTeam() {
    Scoreboard board = mock(Scoreboard.class);
    Team old = mock(Team.class), next = mock(Team.class);
    when(board.getEntryTeam("Player")).thenReturn(old);
    when(old.getName()).thenReturn(PlayerTeams.name(player, 26));
    when(old.getEntries()).thenReturn(Collections.emptySet());
    when(board.registerNewTeam(PlayerTeams.name(player, 0))).thenReturn(next);
    PlayerTeams.sync(board, player, "Player", 0, "§4§lADMIN §4", "");
    verify(old).removeEntry("Player");
    verify(old).unregister();
    verify(next).addEntry("Player");
    verify(board, never()).getTeams();
  }

  @Test
  public void quitRemovesOwnedEntryAndEmptyTeam() {
    Scoreboard board = mock(Scoreboard.class);
    Team team = mock(Team.class);
    when(board.getEntryTeam("Player")).thenReturn(team);
    when(team.getName()).thenReturn(PlayerTeams.name(player, 0));
    when(team.getEntries()).thenReturn(Collections.emptySet());
    PlayerTeams.remove(board, "Player");
    verify(team).removeEntry("Player");
    verify(team).unregister();
    verify(board, never()).getTeams();
  }

  @Test
  public void cleanupDoesNotRemoveAnotherPluginsTeam() {
    Scoreboard board = mock(Scoreboard.class);
    Team team = mock(Team.class);
    when(board.getEntryTeam("Player")).thenReturn(team);
    when(team.getName()).thenReturn("wtOtherPlugin");
    PlayerTeams.remove(board, "Player");
    verify(team, never()).removeEntry(anyString());
    verify(team, never()).unregister();
  }
}
