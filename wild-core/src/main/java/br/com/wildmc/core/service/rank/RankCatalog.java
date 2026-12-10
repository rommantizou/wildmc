package br.com.wildmc.core.service.rank;

import java.util.*;

/** The same progression is used by Academy and HG; XP is stored separately. */
public final class RankCatalog {
  private static final String[] NAMES = {"Bronze", "Silver", "Gold", "Platinum", "Emerald", "Diamond", "Master", "Champion"};
  private static final String[] COLORS = {"§7", "§8", "§6", "§3", "§a", "§b", "§c", "§4"};
  private static final String[] SYMBOLS = {"☆", "✶", "✷", "❖", "✦", "✹", "❀", "❂"};
  private static final String[] DIVISIONS = {"I", "II", "III", "IV", "V"};
  private static final long[][] LIMITS = {
    {0, 30, 70, 87, 103}, {120, 190, 280, 320, 360}, {400, 550, 750, 834, 917},
    {1000, 1350, 1800, 2017, 2234}, {2450, 3200, 4300, 4900, 5500},
    {6100, 7500, 9900, 10934, 11967}, {13000, 17000, 22500, 25000, 27500}, {30000, 50000, 100000}
  };

  public static final class Rank {
    public final String name, badge;
    public final long minimum;
    Rank(int tier, int division) {
      name = COLORS[tier] + NAMES[tier] + " " + DIVISIONS[division] + SYMBOLS[tier];
      badge = " " + COLORS[tier] + DIVISIONS[division] + SYMBOLS[tier];
      minimum = LIMITS[tier][division];
    }
  }

  public static Rank at(long xp) {
    int tier = 0, division = 0;
    for (int i = 0; i < LIMITS.length; i++) for (int d = 0; d < LIMITS[i].length; d++)
      if (xp >= LIMITS[i][d]) { tier = i; division = d; }
    return new Rank(tier, division);
  }

  public static List<String> lines() {
    List<String> result = new ArrayList<>();
    for (int tier = NAMES.length - 1; tier >= 0; tier--) {
      StringBuilder line = new StringBuilder(COLORS[tier] + SYMBOLS[tier] + " " + NAMES[tier] + ": ");
      for (int d = 0; d < LIMITS[tier].length; d++) {
        if (d > 0) line.append("§7, ").append(COLORS[tier]);
        line.append(DIVISIONS[d]).append(SYMBOLS[tier]);
      }
      result.add(line.toString());
    }
    return Collections.unmodifiableList(result);
  }
}
