package br.com.wildmc.shared.ui.hg.leaderboard;

import java.util.*;

final class HgLeaderboardMode {
  private String mode;

  HgLeaderboardMode(String saved) {
    mode = "scrim".equals(saved) ? "scrim" : "hg";
  }

  String id() {
    return mode;
  }

  void next() {
    mode = mode.equals("hg") ? "scrim" : "hg";
  }

  List<String> lines() {
    return Arrays.asList(
        "§2§lSELECIONAR MODO:",
        (mode.equals("hg") ? "§a" : "§7") + "HG Mix",
        (mode.equals("scrim") ? "§a" : "§7") + "Scrim",
        "§eClique para alterar!");
  }
}
