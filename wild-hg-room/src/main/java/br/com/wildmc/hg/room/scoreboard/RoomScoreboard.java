package br.com.wildmc.hg.room.scoreboard;

import br.com.wildmc.hg.room.match.MatchState;
import br.com.wildmc.hg.room.match.RoomMatch;
import br.com.wildmc.shared.ui.scoreboard.SharedScoreboard;
import java.util.Arrays;
import java.util.List;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

public final class RoomScoreboard extends SharedScoreboard {
  public RoomScoreboard(JavaPlugin plugin, int roomId, int capacity, RoomMatch match) {
    super(
        plugin,
        "hgroom",
        "§2§lDOUBLE KIT",
        (profile, players) -> lines(
            profile, match.phase() == MatchState.Phase.WAITING ? players : match.aliveCount(),
            capacity, match.phase(), match.invincibilitySeconds(), roomId));
  }

  static List<String> lines(
      ConfigurationSection profile, int players, int capacity, MatchState.Phase phase,
      int invincibilitySeconds, int roomId) {
    if (phase == MatchState.Phase.RUNNING) {
      int seconds = Math.max(0, invincibilitySeconds);
      return Arrays.asList(
          "§fInvencível por: §7" + String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60),
          "§fJogadores: §7" + players + "/" + capacity,
          "",
          "§fKit 1: §6" + profile.getString("hg.kit-1", "Nenhum"),
          "§fKit 2: §6" + profile.getString("hg.kit-2", "Nenhum"),
          "",
          "§fSala: §a#" + roomId,
          "",
          "§ewildmc.com.br");
    }
    return Arrays.asList(
        "",
        phase == MatchState.Phase.WAITING
            ? "§fIniciando em: §73:00"
            : phase == MatchState.Phase.RUNNING
                ? "§fPartida: §aEm andamento"
                : "§fPartida: §cEncerrada",
        "§fJogadores: §7" + players + "/" + capacity,
        "",
        "§ewildmc.com.br");
  }
}
