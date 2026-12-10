package br.com.wildmc.duels.gladiator;

import java.io.*;
import java.nio.file.Files;
import org.junit.Test;
import static org.junit.Assert.*;

public class ArenaMapTest {
  @Test public void tabHidesOnlyWaitingNamesAndDoesNotShowElo() {
    assertEquals("§7§kJogador§r",GladiatorRooms.tabName("Jogador",false));
    assertEquals("§7Jogador§r",GladiatorRooms.tabName("Jogador",true));
    assertEquals("§cJogador§r",GladiatorRooms.tabName("§c","Jogador",true));
    assertEquals("§9Jogador§r",GladiatorRooms.tabName("§9","Jogador",true));
  }
  @Test public void combatBoardShowsElapsedTimeBothPingsAndPersonalStreak() {
    java.util.List<String> lines=GladiatorRooms.fightingLines(125,"Vermelho",43,"Azul",128,7);
    assertEquals(10,lines.size());assertEquals("§fModo: §a1v1",lines.get(1));
    assertEquals("§fTempo: §a2:05",lines.get(2));
    assertEquals("§cVermelho: §743ms",lines.get(4));
    assertEquals("§9Azul: §7128ms",lines.get(5));
    assertEquals("§fWinstreak: §77",lines.get(7));
    assertEquals("§fTempo: §a0:00",GladiatorRooms.fightingLines(0,"A",0,"B",0,0).get(2));
  }
  @Test public void templatePreservesBlocksDataAndSpawns() throws Exception {
    File folder=Files.createTempDirectory("wild-arena-test").toFile();
    try {
      ArenaMap original=new ArenaMap("padrao","Padrão",2,2,1,
          new short[]{1,5,0,159},new byte[]{0,2,0,14},
          new double[][]{{.5,1,.5,90,0},{1.5,1,.5,-90,12}},
          new double[]{1,1,.5,180,20});
      original.save(folder);
      ArenaMap copy=ArenaMap.load(new File(folder,"padrao.arena"));
      assertArrayEquals(original.blocks,copy.blocks);assertArrayEquals(original.data,copy.data);
      assertArrayEquals(original.spawns[1],copy.spawns[1],0);
      assertArrayEquals(original.waiting,copy.waiting,0);
      assertFalse(java.util.Arrays.equals(copy.waiting,copy.spawns[0]));
      original.blocks[0]=20;original.save(folder);
      assertEquals(20,ArenaMap.load(new File(folder,"padrao.arena")).blocks[0]);
      assertEquals(1,folder.listFiles().length);
    } finally {for(File file:folder.listFiles())file.delete();folder.delete();}
  }
  @Test public void previousTemplatesStillLoadWithoutWaitingSpawn() throws Exception {
    File file=File.createTempFile("wild-arena-v1",".arena");
    try {
      double[][] spawns={{.5,1,.5,90,0},{1.5,1,.5,-90,0}};
      try(DataOutputStream out=new DataOutputStream(new FileOutputStream(file))) {
        out.writeInt(1);out.writeUTF("Padrão");out.writeInt(1);out.writeInt(1);out.writeInt(1);
        for(double[] spawn:spawns)for(double value:spawn)out.writeDouble(value);
        out.writeShort(1);out.writeByte(0);
      }
      ArenaMap map=ArenaMap.load(file);
      assertArrayEquals(spawns[0],map.waiting,0);
      assertArrayEquals(spawns[1],map.spawns[1],0);
    } finally {file.delete();}
  }
  @Test public void regionCannotExceedWorldHeightOrBlockBudget() {
    for(int[] dimensions:new int[][]{{1000,1000,1000},{1,225,1},{0,2,3},{Integer.MAX_VALUE,2,Integer.MAX_VALUE}}) {
      try {ArenaMap.volume(dimensions[0],dimensions[1],dimensions[2]);fail("Unsafe region accepted");}
      catch(IllegalArgumentException expected) {}
    }
    assertEquals(250000,ArenaMap.volume(50,100,50));
  }
  @Test public void waitingBoardUsesRoomPopulationAndPersonalStreak() {
    java.util.List<String> lines=GladiatorRooms.lines("Padrão",1,false,false,12);
    assertEquals(9,lines.size());assertEquals("§fMapa: §aPadrão",lines.get(1));
    assertEquals("§fJogadores: §a1/2",lines.get(2));assertEquals("§fAguardando...",lines.get(4));
    assertEquals("§fWinstreak: §712",lines.get(6));
  }
}
