package br.com.wildmc.duels.room;

import java.util.*;
import org.bukkit.*;
import org.bukkit.generator.*;

/** Full-height empty chunks, including all future chunks outside the arena. */
public final class VoidGenerator extends ChunkGenerator {
  @Override public ChunkData generateChunkData(World world,Random random,int x,int z,BiomeGrid biomes) {
    for(int bx=0;bx<16;bx++)for(int bz=0;bz<16;bz++)biomes.setBiome(bx,bz,org.bukkit.block.Biome.PLAINS);
    return createChunkData(world);
  }
  @Override public boolean canSpawn(World world,int x,int z){return true;}
  @Override public Location getFixedSpawnLocation(World world,Random random){return new Location(world,.5,65,.5);}
  @Override public List<BlockPopulator> getDefaultPopulators(World world){return Collections.emptyList();}
  public static World create(String name) {
    World world=new WorldCreator(name).generator(new VoidGenerator()).generateStructures(false).seed(0).createWorld();
    if(world==null)throw new IllegalStateException("Não foi possível criar o mundo void: "+name);
    world.setKeepSpawnInMemory(false);world.setAutoSave(false);world.setTime(6000);
    world.setStorm(false);world.setThundering(false);
    world.setGameRuleValue("doDaylightCycle","false");world.setGameRuleValue("doMobSpawning","false");
    world.setGameRuleValue("doFireTick","false");world.setGameRuleValue("randomTickSpeed","0");
    return world;
  }
}
