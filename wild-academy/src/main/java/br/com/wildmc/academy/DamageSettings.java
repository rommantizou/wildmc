package br.com.wildmc.academy;

import org.bukkit.configuration.ConfigurationSection;

final class DamageSettings {
  static final double[] HEARTS = {1, 2, 3, 3.5, 4, 4.5};
  final int level, interval;
  final boolean cocoa, armor, drops, wither, full;

  DamageSettings(ConfigurationSection data) {
    level = Math.max(0, Math.min(5, data.getInt("level", 1)));
    double frequency = data.getDouble("frequency", 0.5);
    if (Double.isNaN(frequency) || Double.isInfinite(frequency)) frequency = 0.5;
    interval = (int) Math.round(Math.max(0.1, Math.min(1.5, frequency)) * 20);
    cocoa = data.getBoolean("cocoa");
    armor = data.getBoolean("armor");
    drops = data.getBoolean("drops");
    wither = data.getBoolean("wither");
    full = data.getBoolean("full");
  }

  double damage() {
    return HEARTS[level] * 2;
  }
}
