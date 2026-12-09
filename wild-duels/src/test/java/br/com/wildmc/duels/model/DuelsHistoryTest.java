package br.com.wildmc.duels.model;

import static org.junit.Assert.*;

import java.util.Arrays;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;

public class DuelsHistoryTest {
  @Test
  public void repeatedModeDoesNotDuplicateAndOnlyTheTwoMostRecentRemain() {
    YamlConfiguration profile = new YamlConfiguration();
    DuelsHistory.record(profile, DuelsMode.SUMO);
    assertEquals(
        Arrays.asList(DuelsMode.SUMO, DuelsMode.GLADIATOR), DuelsHistory.displayed(profile));
    DuelsHistory.record(profile, DuelsMode.BOXING);
    DuelsHistory.record(profile, DuelsMode.BOXING);
    assertEquals(Arrays.asList("boxing", "sumo"), profile.getStringList(DuelsHistory.PATH));
    DuelsHistory.record(profile, DuelsMode.SUMO);
    assertEquals(Arrays.asList("sumo", "boxing"), profile.getStringList(DuelsHistory.PATH));
    DuelsHistory.record(profile, DuelsMode.UHC);
    assertEquals(Arrays.asList("uhc", "sumo"), profile.getStringList(DuelsHistory.PATH));
  }

  @Test
  public void invalidNamesAndDuplicatesAreIgnoredAndAliasesPersistCanonically() throws Exception {
    YamlConfiguration profile = new YamlConfiguration();
    profile.set(DuelsHistory.PATH, Arrays.asList("missing", "Sumô", "sumo", "FAST_TRAP"));
    String before = profile.saveToString();
    assertEquals(
        Arrays.asList(DuelsMode.SUMO, DuelsMode.FAST_TRAP), DuelsHistory.displayed(profile));
    assertEquals(before, profile.saveToString());
    DuelsHistory.record(profile, DuelsMode.FAST_TRAP);
    YamlConfiguration loaded = new YamlConfiguration();
    loaded.loadFromString(profile.saveToString());
    assertEquals(Arrays.asList("fast-trap", "sumo"), loaded.getStringList(DuelsHistory.PATH));
    assertEquals(
        Arrays.asList(DuelsMode.FAST_TRAP, DuelsMode.SUMO), DuelsHistory.displayed(loaded));
  }
}
