package br.com.wildmc.academy.damage;

import static org.junit.Assert.*;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;

public class DamageSettingsTest {
  @Test
  public void nonFiniteFrequencyUsesSameDefaultForMenuAndTraining() {
    for (double value :
        new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
      YamlConfiguration config = new YamlConfiguration();
      config.set("frequency", value);
      DamageSettings settings = new DamageSettings(config);
      assertEquals(.5, settings.frequency, 0);
      assertEquals(10, settings.interval);
    }
  }

  @Test
  public void frequencyAndLevelAreClampedWithoutChangingStoredPreferences() {
    YamlConfiguration config = new YamlConfiguration();
    config.set("frequency", -5);
    config.set("level", 100);
    DamageSettings settings = new DamageSettings(config);
    assertEquals(.1, settings.frequency, 0);
    assertEquals(2, settings.interval);
    assertEquals(9, settings.damage(), 0);
    assertEquals(100, config.getInt("level"));
    config.set("frequency", 100);
    assertEquals(30, new DamageSettings(config).interval);
  }
}
