package br.com.wildmc.maps;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

/** Offline map factory: never runs on a match backend or modifies existing originals. */
public final class MapGenerator extends JavaPlugin implements CommandExecutor {
  private final Deque<Job> queue=new ArrayDeque<>();
  private String status="Ocioso";
  private boolean busy,failed;
  private Path output;
  private String presetId;
  @Override public void onEnable() {
    saveDefaultConfig();
    try(java.util.jar.JarFile jar=new java.util.jar.JarFile(getFile())) {
      Enumeration<java.util.jar.JarEntry> entries=jar.entries();
      while(entries.hasMoreElements()) {
        java.util.jar.JarEntry entry=entries.nextElement();
        if(!entry.isDirectory()&&(entry.getName().startsWith("preset/")||entry.getName().startsWith("presets/"))&&!new File(getDataFolder(),entry.getName()).exists())saveResource(entry.getName(),false);
      }
    }catch(IOException error){throw new IllegalStateException("Não foi possível extrair o preset",error);}
    getCommand("hgmap").setExecutor(this);
    presetId=getConfig().getString("preset","harvy-v2");
    if(!presetId.matches("[a-z0-9_-]{1,32}"))throw new IllegalArgumentException("Preset inválido");
    output=Paths.get(getConfig().getString("output-directory","generated-maps")).toAbsolutePath().normalize();
    if(getConfig().getBoolean("auto-start")) Bukkit.getScheduler().runTask(this,()->{
      try {
        for(String value:getConfig().getStringList("jobs")) {
          String[] parts=value.split(":");
          if(parts.length!=2)throw new IllegalArgumentException("Job inválido: "+value);
          enqueue(parts[0],Long.parseLong(parts[1]),getConfig().getInt("radius",512));
        }
        next();
      } catch(Exception error){fail(error);}
    });
  }
  private void enqueue(String id,long seed,int radius)throws IOException {
    if(!id.matches("[a-z0-9_-]{1,16}")||radius<128||radius>2048)
      throw new IllegalArgumentException("Use ID com até 16 letras/números/_/- e raio entre 128 e 2048.");
    if(Files.exists(output.resolve(id))) {
      Path marker=output.resolve(id).resolve("wild-map.properties");
      Properties metadata=new Properties();
      if(Files.isRegularFile(marker))try(InputStream in=Files.newInputStream(marker)){metadata.load(in);}
      if(Long.toString(seed).equals(metadata.getProperty("seed"))&&Integer.toString(radius).equals(metadata.getProperty("radius"))&&presetId.equals(metadata.getProperty("preset"))) {
        getLogger().info("Mapa já concluído: "+id);return;
      }
      throw new IOException("Destino existente preservado: "+output.resolve(id));
    }
    if(queue.stream().anyMatch(job->job.id.equals(id))||Bukkit.getWorld("tc-"+id)!=null)
      throw new IOException("ID já está na fila, em geração ou tem mundo de trabalho preservado: "+id);
    queue.add(new Job(id,seed,radius));
  }
  private void next() {
    if(busy||failed)return;
    Job job=queue.poll();
    if(job==null){status="Concluído";getLogger().info("HG_MAPS_COMPLETE");if(getConfig().getBoolean("shutdown-when-finished"))Bukkit.shutdown();return;}
    busy=true;
    try {
      String name="tc-"+job.id;
      Path world=Bukkit.getWorldContainer().toPath().toAbsolutePath().normalize().resolve(name);
      boolean resume=Files.exists(world);
      if(resume&&!getConfig().getBoolean("resume",false))throw new IOException("Mundo de trabalho já existe: "+world+". Use resume: true para continuar com a mesma seed e preset.");
      Path preset=presetId.equals("wild-natural-v1")?getDataFolder().toPath().resolve("preset"):getDataFolder().toPath().resolve("presets").resolve(presetId);
      Path settings=Bukkit.getPluginManager().getPlugin("TerrainControl").getDataFolder().toPath().resolve("worlds").resolve(name);
      if(!Files.isRegularFile(preset.resolve("WorldConfig.ini")))throw new IOException("Preset ausente");
      if(Files.exists(settings)) {
        if(!resume)throw new IOException("Configuração já existe: "+settings);
        try(java.util.stream.Stream<Path> files=Files.walk(preset)) {
          for(Path file:(Iterable<Path>)files.filter(Files::isRegularFile)::iterator) {
            Path previous=settings.resolve(preset.relativize(file));
            if(!Files.exists(previous)&&preset.relativize(file).toString().startsWith("BiomeConfigs"))
              previous=settings.resolve("WorldBiomes").resolve(file.getFileName());
            if(!Files.isRegularFile(previous)||!Arrays.equals(Files.readAllBytes(file),Files.readAllBytes(previous)))
              throw new IOException("O preset foi alterado; use outro ID em vez de retomar "+name);
          }
        }
      } else copy(preset,settings);
      ChunkGenerator generator=Bukkit.getPluginManager().getPlugin("TerrainControl").getDefaultWorldGenerator(name,"");
      if(generator==null)throw new IOException("TerrainControl não forneceu o gerador; recusando mundo vanilla.");
      World generated=Bukkit.createWorld(new WorldCreator(name).seed(job.seed).generator(generator));
      if(generated==null||generated.getGenerator()==null)throw new IOException("Mundo não foi criado com TerrainControl");
      if(generated.getSeed()!=job.seed)throw new IOException("Seed diferente no mundo preservado: "+name);
      generated.setKeepSpawnInMemory(false);generated.setAutoSave(false);
      generated.setGameRuleValue("doMobSpawning","false");generated.setGameRuleValue("randomTickSpeed","0");
      // Reserve another 16 chunks beyond the playable border for client view distance.
      int edge=(job.radius+255)/16+2;
      new BukkitRunnable(){int x=-edge,z=-edge,done,lastPercent=-1;final int total=(2*edge+1)*(2*edge+1);
        public void run(){try {
          long end=System.nanoTime()+Math.max(1,Math.min(45,getConfig().getInt("tick-budget-ms",40)))*1000000L;
          int quota=Math.max(1,Math.min(32,getConfig().getInt("chunks-per-tick",4)));
          do {
            generated.loadChunk(x,z,true);done++;
            if(++x>edge){x=-edge;z++;
              for(Chunk chunk:generated.getLoadedChunks())if(chunk.getZ()<z-3)generated.unloadChunk(chunk.getX(),chunk.getZ(),true,false);
            }
            int percent=done*100/total;status=job.id+": "+percent+"% ("+done+"/"+total+")";
            if(percent/10!=lastPercent/10||lastPercent<0){getLogger().info(status);lastPercent=percent;}
            if(z>edge){cancel();verify(job,generated,world,edge-1);return;}
          } while(--quota>0&&System.nanoTime()<end);
        }catch(Exception error){cancel();fail(error);}}
      }.runTaskTimer(this,1,1);
    }catch(Exception error){fail(error);}
  }
  private void verify(Job job,World generated,Path world,int edge) {
    net.minecraft.server.v1_8_R3.ChunkProviderServer provider=((org.bukkit.craftbukkit.v1_8_R3.CraftWorld)generated).getHandle().chunkProviderServer;
    new BukkitRunnable(){int x=-edge,z=-edge,done;
      public void run(){try {
        long end=System.nanoTime()+40000000L;
        int quota=32;
        do {
          // Population needs neighboring chunks; a load alone does not guarantee decoration.
          for(int dx=0;dx<=1;dx++)for(int dz=0;dz<=1;dz++)generated.loadChunk(x+dx,z+dz,true);
          net.minecraft.server.v1_8_R3.Chunk chunk=provider.getChunkAt(x,z);
          if(!chunk.isDone())provider.getChunkAt(provider,x,z);
          if(!chunk.isDone())throw new IOException("Chunk sem decoração: "+x+","+z);
          chunk.mustSave=true;provider.saveChunk(chunk);done++;
          status="Conferindo "+job.id+": "+done+"/"+((2*edge+1)*(2*edge+1));
          if(++x>edge){x=-edge;z++;for(Chunk old:generated.getLoadedChunks())if(old.getZ()<z-3)generated.unloadChunk(old.getX(),old.getZ(),true,false);}
          if(z>edge){cancel();finish(job,generated,world);return;}
        }while(--quota>0&&System.nanoTime()<end);
      }catch(Exception error){cancel();fail(error);}}
    }.runTaskTimer(this,1,1);
  }
  private void finish(Job job,World generated,Path world)throws IOException {
    generated.setGameRuleValue("doMobSpawning","true");generated.setGameRuleValue("randomTickSpeed","3");
    generated.setSpawnLocation(0,Math.max(1,generated.getHighestBlockYAt(0,0)+1),0);
    generated.save();
    if(!Bukkit.unloadWorld(generated,true))throw new IOException("Não foi possível descarregar "+generated.getName());
    status="Exportando "+job.id;
    Bukkit.getScheduler().runTaskAsynchronously(this,()->{
      try {
        // Spigot queues region writes; unloading alone is insufficient before copying.
        net.minecraft.server.v1_8_R3.FileIOThread.a().b();
        Files.createDirectories(output);
        Path temp=output.resolve(".generating-"+job.id+"-"+UUID.randomUUID());
        copy(world,temp);
        Properties metadata=new Properties();metadata.setProperty("seed",Long.toString(job.seed));metadata.setProperty("radius",Integer.toString(job.radius));
        metadata.setProperty("generator","TerrainControl 2.7.2");metadata.setProperty("preset",presetId);
        try(OutputStream out=Files.newOutputStream(temp.resolve("wild-map.properties"))){metadata.store(out,"Completed HG original");}
        Files.move(temp,output.resolve(job.id));
        Bukkit.getScheduler().runTask(this,()->{getLogger().info("HG_MAP_READY "+job.id+" -> "+output.resolve(job.id));busy=false;next();});
      } catch(Exception error){Bukkit.getScheduler().runTask(this,()->fail(error));}
    });
  }
  private void fail(Exception error){failed=true;status="Falhou: "+error.getMessage();getLogger().log(java.util.logging.Level.SEVERE,status,error);if(getConfig().getBoolean("shutdown-when-finished"))Bukkit.shutdown();}
  @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
    if(!sender.hasPermission("wild.maps.admin")){sender.sendMessage("§cSem permissão.");return true;}
    if(args.length==1&&args[0].equalsIgnoreCase("status")){sender.sendMessage("§e"+status+"; fila: "+queue.size());return true;}
    if(args.length>=3&&args.length<=4&&args[0].equalsIgnoreCase("generate")){
      try{if(failed)throw new IllegalStateException("Corrija o erro e reinicie o gerador.");enqueue(args[1],Long.parseLong(args[2]),args.length==4?Integer.parseInt(args[3]):getConfig().getInt("radius",512));next();sender.sendMessage("§aMapa solicitado.");}
      catch(Exception error){sender.sendMessage("§c"+error.getMessage());}return true;
    }
    sender.sendMessage("§e/hgmap generate <id> <seed> [raio] | /hgmap status");return true;
  }
  private static void copy(Path source,Path destination)throws IOException {
    Files.walkFileTree(source,new SimpleFileVisitor<Path>() {
      @Override public FileVisitResult preVisitDirectory(Path path,BasicFileAttributes attrs)throws IOException{
        if(Files.isSymbolicLink(path))throw new IOException("Link não permitido: "+path);
        String name=path.getFileName().toString();if(name.equals("playerdata")||name.equals("stats")||name.equals("players"))return FileVisitResult.SKIP_SUBTREE;
        Files.createDirectories(destination.resolve(source.relativize(path)));return FileVisitResult.CONTINUE;
      }
      @Override public FileVisitResult visitFile(Path path,BasicFileAttributes attrs)throws IOException{
        if(!attrs.isRegularFile())throw new IOException("Arquivo não regular: "+path);
        if(!Arrays.asList("uid.dat","session.lock").contains(path.getFileName().toString()))Files.copy(path,destination.resolve(source.relativize(path)));
        return FileVisitResult.CONTINUE;
      }
    });
  }
  private static final class Job {final String id;final long seed;final int radius;Job(String id,long seed,int radius){this.id=id;this.seed=seed;this.radius=radius;}}
}
