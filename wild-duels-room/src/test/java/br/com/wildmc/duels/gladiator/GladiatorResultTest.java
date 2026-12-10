package br.com.wildmc.duels.gladiator;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;
import static org.junit.Assert.*;

public class GladiatorResultTest {
  @Test public void winnerGainsExactlyWhatLoserLosesAndOtherModesRemainIntact() {
    YamlConfiguration winner=new YamlConfiguration(),loser=new YamlConfiguration();
    winner.set("stats.duels.gladiator.elo",100);loser.set("stats.duels.gladiator.elo",7);
    loser.set("stats.duels.gladiator.winstreak",8);winner.set("stats.duels.sumo.elo",600);
    GladiatorResult.apply(winner,true,10);GladiatorResult.apply(loser,false,10);
    assertEquals(110,winner.getLong("stats.duels.gladiator.elo"));
    assertEquals(-3,loser.getLong("stats.duels.gladiator.elo"));
    assertEquals(107,winner.getLong("stats.duels.gladiator.elo")+loser.getLong("stats.duels.gladiator.elo"));
    assertEquals(1,winner.getLong("stats.duels.gladiator.wins"));
    assertEquals(1,loser.getLong("stats.duels.gladiator.losses"));
    assertEquals(1,winner.getLong("stats.duels.gladiator.winstreak"));
    assertEquals(0,loser.getLong("stats.duels.gladiator.winstreak"));
    assertEquals(600,winner.getLong("stats.duels.sumo.elo"));
  }
}
