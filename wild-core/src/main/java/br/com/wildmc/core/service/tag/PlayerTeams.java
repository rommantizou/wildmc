package br.com.wildmc.core.service.tag;

import java.util.UUID;
import java.util.regex.Pattern;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

final class PlayerTeams {
  private static final Pattern OWNED = Pattern.compile("wt[0-9]{3}[a-f0-9]{11}");

  static String name(UUID player, int priority) {
    if (priority < 0 || priority > 999) throw new IllegalArgumentException("Prioridade inválida.");
    return "wt"
        + (priority < 10 ? "00" : priority < 100 ? "0" : "")
        + priority
        + player.toString().replace("-", "").substring(0, 11);
  }

  static void sync(
      Scoreboard board, UUID player, String entry, int priority, String prefix, String suffix) {
    String name = name(player, priority);
    Team previous = board.getEntryTeam(entry);
    if (previous != null && !previous.getName().equals(name) && owned(previous)) {
      previous.removeEntry(entry);
      if (previous.getEntries().isEmpty()) previous.unregister();
    }
    Team team = board.getTeam(name);
    if (team == null) team = board.registerNewTeam(name);
    if (!prefix.equals(team.getPrefix())) team.setPrefix(prefix);
    if (!suffix.equals(team.getSuffix())) team.setSuffix(suffix);
    if (!team.hasEntry(entry)) team.addEntry(entry);
  }

  static boolean owned(Team team) {
    return OWNED.matcher(team.getName()).matches();
  }

  static void remove(Scoreboard board, String entry) {
    Team team = board.getEntryTeam(entry);
    if (team == null || !owned(team)) return;
    team.removeEntry(entry);
    if (team.getEntries().isEmpty()) team.unregister();
  }
}
