package br.com.wildmc.duels.model;

import java.util.*;
import org.bukkit.configuration.ConfigurationSection;

public final class DuelsHistory {
  public static final String PATH = "duels.recent-modes";

  private DuelsHistory() {}

  private static LinkedHashSet<DuelsMode> played(ConfigurationSection profile) {
    LinkedHashSet<DuelsMode> modes = new LinkedHashSet<>();
    for (String id : profile.getStringList(PATH)) {
      DuelsMode mode = DuelsMode.find(id);
      if (mode != null) modes.add(mode);
      if (modes.size() == 2) break;
    }
    return modes;
  }

  public static List<DuelsMode> displayed(ConfigurationSection profile) {
    LinkedHashSet<DuelsMode> modes = played(profile);
    modes.add(DuelsMode.GLADIATOR);
    modes.add(DuelsMode.DIGGER);
    return new ArrayList<>(modes).subList(0, 2);
  }

  public static void record(ConfigurationSection profile, DuelsMode mode) {
    Objects.requireNonNull(mode, "Modalidade obrigatória.");
    LinkedHashSet<DuelsMode> modes = new LinkedHashSet<>();
    modes.add(mode);
    modes.addAll(played(profile));
    List<String> recent = new ArrayList<>();
    for (DuelsMode value : modes) {
      recent.add(value.id);
      if (recent.size() == 2) break;
    }
    profile.set(PATH, recent);
  }
}
