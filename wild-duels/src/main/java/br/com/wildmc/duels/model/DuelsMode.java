package br.com.wildmc.duels.model;

import java.text.Normalizer;
import java.util.Locale;

public enum DuelsMode {
  SOPA("sopa", "Sopa"),
  SUMO("sumo", "Sumô"),
  GLADIATOR("gladiator", "Gladiator"),
  BOXING("boxing", "Boxing"),
  SIMULATOR("simulator", "Simulator"),
  DIGGER("digger", "Digger"),
  FAST_TRAP("fast-trap", "Fast Trap"),
  UHC("uhc", "UHC"),
  SCRIM("scrim", "Scrim");

  public final String id;
  public final String title;

  DuelsMode(String id, String title) {
    this.id = id;
    this.title = title;
  }

  public static DuelsMode find(String name) {
    if (name == null) return null;
    String normalized =
        Normalizer.normalize(name.trim(), Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "")
            .toLowerCase(Locale.ROOT)
            .replace(' ', '-')
            .replace('_', '-');
    for (DuelsMode mode : values()) if (mode.id.equals(normalized)) return mode;
    return null;
  }
}
