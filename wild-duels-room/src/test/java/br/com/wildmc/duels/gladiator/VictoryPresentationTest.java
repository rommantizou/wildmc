package br.com.wildmc.duels.gladiator;

import org.bukkit.ChatColor;
import org.junit.Test;
import static org.junit.Assert.*;

public class VictoryPresentationTest {
  @Test public void titleNeverDisappearsAndKeepsTheWordThroughoutTheCelebration() {
    boolean gold=false,yellow=false,white=false;
    for(int tick=0;tick<VictoryPresentation.durationTicks()*2;tick++) {
      String frame=VictoryPresentation.title(tick);
      assertEquals("VITÓRIA",ChatColor.stripColor(frame));
      gold|=frame.contains("§6");yellow|=frame.contains("§e");white|=frame.contains("§f");
    }
    assertTrue(gold&&yellow&&white);
  }
  @Test public void returnWaitsForBothTheLastLaunchAndTheLastExplosionAudio() {
    int lastLaunch=(VictoryPresentation.BURSTS-1)*VictoryPresentation.INTERVAL;
    assertTrue(VictoryPresentation.durationTicks()>=lastLaunch+33);
    assertTrue(VictoryPresentation.durationTicks()>=lastLaunch+VictoryPresentation.DETONATION_DELAY+1+20);
    assertEquals(133,VictoryPresentation.durationTicks());
  }
}
