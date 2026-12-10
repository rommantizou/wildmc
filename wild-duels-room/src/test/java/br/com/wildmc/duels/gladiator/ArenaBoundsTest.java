package br.com.wildmc.duels.gladiator;
import org.junit.Test;
import static org.junit.Assert.*;
public class ArenaBoundsTest {
  @Test public void includesGeometryBeyondAllSixFacesWithAirMargin() {
    int[] bounds=ArenaBounds.expand(new int[]{-1,49,-2,1,51,2},
        (x,y,z)->x>=-4&&x<=6&&y>=40&&y<=70&&z>=-7&&z<=8);
    assertArrayEquals(new int[]{-5,39,-8,7,71,9},bounds);
  }
  @Test public void includesNearbyDetachedLeavesAboveAnAirGap() {
    int[] b=ArenaBounds.expand(new int[]{-2,48,-2,2,65,2},(x,y,z)->x==0&&z==0&&(y==50||y==70));
    assertTrue(b[4]>70);
  }
  @Test public void keepsSelectionWhenAlreadySurroundedByAir() {
    int[] initial={-10,20,-10,10,80,10};
    assertArrayEquals(initial,ArenaBounds.expand(initial,(x,y,z)->x==0&&y==50&&z==0));
  }
  @Test public void refusesOversizedConnectedTerrainInsteadOfSavingACutMap() {
    try {ArenaBounds.expand(new int[]{0,50,0,2,52,2},(x,y,z)->true);fail();}
    catch(IllegalArgumentException expected) {}
  }
}
