package br.com.wildmc.hg.room.match;

import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/** Removes the wooden coliseum barriers and releases participants who have not left. */
public final class ColiseumDeparture implements AutoCloseable {
  private final JavaPlugin plugin;
  private final BukkitScheduler scheduler;
  private final BooleanSupplier running;
  private final Predicate<Player> playing;
  private final Map<UUID,Player> pending = new LinkedHashMap<>();
  private World world;
  private Layout layout;
  private BukkitTask task;
  private boolean open;

  public ColiseumDeparture(JavaPlugin plugin, BooleanSupplier running, Predicate<Player> playing) {
    this(plugin, Bukkit.getScheduler(), running, playing);
  }

  ColiseumDeparture(JavaPlugin plugin, BukkitScheduler scheduler, BooleanSupplier running,
      Predicate<Player> playing) {
    this.plugin=plugin;this.scheduler=scheduler;this.running=running;this.playing=playing;
  }

  public void prepare(World world, Layout layout) {
    close();this.world=world;this.layout=layout;
    setOpen(false);
  }

  public boolean ready() {return world!=null && layout!=null && !layout.gates.isEmpty();}

  public void start(Collection<? extends Player> players) {
    stopTask();pending.clear();setOpen(true);
    for(Player player:players)if(inside(player.getLocation()))pending.put(player.getUniqueId(),player);
    if(!running.getAsBoolean() || pending.isEmpty())return;
    task=scheduler.runTaskTimer(plugin,new Runnable() {
      int seconds;
      @Override public void run() {
        if(!running.getAsBoolean()){close();return;}
        seconds++;
        for(Player player:new ArrayList<>(pending.values())) {
          if(!player.isOnline() || !playing.test(player) || !inside(player.getLocation())) {
            pending.remove(player.getUniqueId());continue;
          }
          if(seconds>=30 && pushOut(player))pending.remove(player.getUniqueId());
        }
        if(pending.isEmpty())stopTask();
      }
    },20L,20L);
  }

  public void moved(Player player,Location destination) {
    if(destination!=null && !inside(destination))pending.remove(player.getUniqueId());
  }

  public void left(Player player) {pending.remove(player.getUniqueId());}

  public boolean opening(Block block) {
    if(block==null || world==null || !world.equals(block.getWorld()) || layout==null)return false;
    for(Opening barrier:layout.barriers)if(barrier.x==block.getX() && barrier.y==block.getY()
        && barrier.z==block.getZ())return true;
    for(Opening gate:layout.gates)if(gate.x==block.getX() && gate.z==block.getZ()
        && (gate.y==block.getY() || gate.y+1==block.getY()))return true;
    return false;
  }

  private boolean inside(Location location) {
    return layout!=null && location.getWorld()!=null && location.getWorld().equals(world)
        && layout.contains(location.getX(),location.getY(),location.getZ());
  }

  private boolean pushOut(Player player) {
    Location from=player.getLocation();
    Opening gate=layout.gates.stream().min(Comparator.comparingDouble(g->
        square(from.getX()-g.x-.5)+square(from.getZ()-g.z-.5))).get();
    double cx=(layout.minX+layout.maxX+1)/2.0,cz=(layout.minZ+layout.maxZ+1)/2.0;
    Vector direction=new Vector(gate.x+.5-cx,0,gate.z+.5-cz).normalize();
    double dx=direction.getX(),dz=direction.getZ();
    double tx=Math.abs(dx)<1e-9?Double.POSITIVE_INFINITY:
        (dx>0?layout.maxX+2.5-cx:layout.minX-1.5-cx)/dx;
    double tz=Math.abs(dz)<1e-9?Double.POSITIVE_INFINITY:
        (dz>0?layout.maxZ+2.5-cz:layout.minZ-1.5-cz)/dz;
    double distance=Math.min(tx,tz);
    Location edge=new Location(world,cx+dx*distance,gate.y+.1,cz+dz*distance);
    edge.setDirection(direction);
    if(!player.teleport(edge))return false;
    player.setFallDistance(0);
    player.setVelocity(direction.multiply(.85).setY(.1));
    return true;
  }

  private static double square(double value) {return value*value;}

  private void setOpen(boolean value) {
    open=value;
    if(world==null || layout==null)return;
    for(Opening barrier:layout.barriers)
      world.getBlockAt(barrier.x,barrier.y,barrier.z).setTypeIdAndData(
          value?0:barrier.type,value?(byte)0:barrier.data,false);
  }

  private void stopTask() {if(task!=null){task.cancel();task=null;}}
  @Override public void close() {stopTask();pending.clear();if(open)setOpen(false);}

  private static boolean fence(int id) {return id==85 || id>=188 && id<=192;}
  private static boolean gate(int id) {return id==107 || id>=183 && id<=187;}

  public static final class Layout {
    private final int minX,maxX,minZ,maxZ,baseY;
    private final List<Opening> gates;
    private final List<Opening> barriers;
    Layout(int minX,int maxX,int minZ,int maxZ,int baseY,List<Opening> gates) {
      this(minX,maxX,minZ,maxZ,baseY,gates,gates);
    }
    private Layout(int minX,int maxX,int minZ,int maxZ,int baseY,List<Opening> gates,List<Opening> barriers) {
      this.minX=minX;this.maxX=maxX;this.minZ=minZ;this.maxZ=maxZ;this.baseY=baseY;
      this.gates=new ArrayList<>(gates);
      this.barriers=new ArrayList<>(barriers);
    }
    boolean contains(double x,double y,double z) {
      return x>=minX && x<maxX+1 && z>=minZ && z<maxZ+1 && y>=baseY-1;
    }
    public int gateCount(){return gates.size();}

    public static Layout fromSchematic(int width,int height,int length,int baseY,byte[] blocks,byte[] data) {
      int minX=-width/2,minZ=-length/2;
      List<Opening> gates=new ArrayList<>();
      List<Opening> barriers=new ArrayList<>();
      double cx=(minX+minX+width)/2.0,cz=(minZ+minZ+length)/2.0;
      double outer=Math.min(width,length)*.42;
      for(int y=0;y<height;y++)for(int z=0;z<length;z++)for(int x=0;x<width;x++) {
        int index=(y*length+z)*width+x,id=blocks[index]&255;
        int wx=minX+x,wz=minZ+z;
        if(fence(id) || gate(id))barriers.add(new Opening(wx,baseY+y,wz,id,data[index]));
        if(gate(id) && square(wx+.5-cx)+square(wz+.5-cz)>=outer*outer) {
          gates.add(new Opening(wx,baseY+y,wz,id,data[index]));continue;
        }
        // Walk-level outer barriers identify the nearest exit; every wooden fence is removed.
        if(!fence(id) || y<1 || y>16 || square(wx+.5-cx)+square(wz+.5-cz)<outer*outer)continue;
        int floor=blocks[index-width*length]&255;
        Material material=Material.getMaterial(floor);
        if(fence(floor) || material==null || !material.isSolid())continue;
        gates.add(new Opening(wx,baseY+y,wz,id,data[index]));
      }
      return new Layout(minX,minX+width-1,minZ,minZ+length-1,baseY,gates,barriers);
    }
  }

  static final class Opening {
    final int x,y,z,type;final byte data;
    Opening(int x,int y,int z,int type,byte data) {
      this.x=x;this.y=y;this.z=z;this.type=type;this.data=data;
    }
  }
}
