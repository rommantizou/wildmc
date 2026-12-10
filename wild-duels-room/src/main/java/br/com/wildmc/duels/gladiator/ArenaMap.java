package br.com.wildmc.duels.gladiator;

import java.io.*;
import java.nio.file.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;

/** Immutable block template. Live matches never modify the source world. */
public final class ArenaMap {
  final String id, title;
  final int width, height, depth;
  final short[] blocks;
  final byte[] data;
  final double[][] spawns;
  final double[] waiting;

  ArenaMap(String id, String title, int width, int height, int depth,
      short[] blocks, byte[] data, double[][] spawns) {
    this(id,title,width,height,depth,blocks,data,spawns,spawns[0].clone());
  }

  ArenaMap(String id, String title, int width, int height, int depth,
      short[] blocks, byte[] data, double[][] spawns, double[] waiting) {
    this.id = id; this.title = title; this.width = width; this.height = height;
    this.depth = depth; this.blocks = blocks; this.data = data; this.spawns = spawns;
    this.waiting = waiting;
  }

  public static int volume(int x, int y, int z) {
    long size = (long) x * y * z;
    if (x < 1 || y < 1 || z < 1 || x > 250000 || z > 250000 || y > 224 || size > 250000)
      throw new IllegalArgumentException("A região deve ter até 250.000 blocos e 224 de altura.");
    return (int) size;
  }

  static ArenaMap capture(String id, Location a, Location b, Location one, Location two) {
    return capture(id,a,b,one,two,one);
  }
  static ArenaMap capture(String id, Location a, Location b, Location one, Location two, Location wait) {
    if (a.getWorld() != b.getWorld() || a.getWorld() != one.getWorld() || a.getWorld() != two.getWorld())
      throw new IllegalArgumentException("As posições devem estar no mesmo mundo.");
    int x = Math.min(a.getBlockX(), b.getBlockX()), y = Math.min(a.getBlockY(), b.getBlockY());
    int z = Math.min(a.getBlockZ(), b.getBlockZ());
    int w = Math.abs(a.getBlockX() - b.getBlockX()) + 1;
    int h = Math.abs(a.getBlockY() - b.getBlockY()) + 1;
    int d = Math.abs(a.getBlockZ() - b.getBlockZ()) + 1;
    int count = volume(w,h,d);
    short[] blocks = new short[count]; byte[] data = new byte[count];
    for (int i=0;i<count;i++) {
      org.bukkit.block.Block block = a.getWorld().getBlockAt(x+i%w, y+i/w/d, z+(i/w)%d);
      if (block.getState() instanceof org.bukkit.inventory.InventoryHolder
          || block.getState() instanceof org.bukkit.block.Sign)
        throw new IllegalArgumentException("Retire baús, placas e outros blocos com dados da região.");
      blocks[i]=(short)block.getTypeId(); data[i]=block.getData();
    }
    double[][] spawns = new double[3][]; int n=0;
    for(Location at : new Location[]{one,two,wait}) {
      if(at.getWorld()!=a.getWorld())throw new IllegalArgumentException("Todos os spawns devem estar no mesmo mundo.");
      double sx=at.getX()-x, sy=at.getY()-y, sz=at.getZ()-z;
      if(sx<0 || sx>=w || sy<0 || sy+1.8>=h || sz<0 || sz>=d)
        throw new IllegalArgumentException("Inclua os dois spawns e espaço acima deles na região.");
      if (!at.getBlock().isEmpty() || !at.clone().add(0,1,0).getBlock().isEmpty()
          || !at.clone().subtract(0,1,0).getBlock().getType().isSolid())
        throw new IllegalArgumentException("Os spawns precisam de chão e dois blocos livres.");
      spawns[n++]=new double[]{sx,sy,sz,at.getYaw(),at.getPitch()};
    }
    if(one.distanceSquared(two)<4) throw new IllegalArgumentException("Separe os dois spawns.");
    return new ArenaMap(id,"Padrão",w,h,d,blocks,data,new double[][]{spawns[0],spawns[1]},spawns[2]);
  }

  static ArenaMap captureComplete(String id,Location a,Location b,Location one,Location two,Location wait) {
    if(a.getWorld()!=b.getWorld())throw new IllegalArgumentException("As posições devem estar no mesmo mundo.");
    World world=a.getWorld();
    int[] bounds=ArenaBounds.expand(new int[]{Math.min(a.getBlockX(),b.getBlockX()),
        Math.min(a.getBlockY(),b.getBlockY()),Math.min(a.getBlockZ(),b.getBlockZ()),
        Math.max(a.getBlockX(),b.getBlockX()),Math.max(a.getBlockY(),b.getBlockY()),Math.max(a.getBlockZ(),b.getBlockZ())},
        (x,y,z)->world.getBlockAt(x,y,z).getType()!=Material.AIR);
    return capture(id,new Location(world,bounds[0],bounds[1],bounds[2]),
        new Location(world,bounds[3],bounds[4],bounds[5]),one,two,wait);
  }

  void save(File folder) throws IOException {
    folder.mkdirs(); Path target=new File(folder,id+".arena").toPath();
    Path temporary=Files.createTempFile(folder.toPath(),id,".tmp");
    try {
      try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temporary)))) {
        out.writeInt(2); out.writeUTF(title); out.writeInt(width); out.writeInt(height); out.writeInt(depth);
        for(double[] spawn:spawns) for(double v:spawn) out.writeDouble(v);
        for(double v:waiting)out.writeDouble(v);
        for(int i=0;i<blocks.length;i++){out.writeShort(blocks[i]);out.writeByte(data[i]);}
      }
      Files.move(temporary,target,StandardCopyOption.REPLACE_EXISTING);
    } finally { Files.deleteIfExists(temporary); }
  }

  static ArenaMap load(File file) throws IOException {
    try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
      int version=in.readInt();
      if(version!=1&&version!=2)throw new IOException("Versão de arena inválida");
      String title=in.readUTF(); int w=in.readInt(),h=in.readInt(),d=in.readInt();
      int count=volume(w,h,d); double[][] spawns=new double[2][5];
      for(double[] spawn:spawns)for(int i=0;i<5;i++)spawn[i]=in.readDouble();
      double[] waiting=spawns[0].clone();
      if(version>=2)for(int i=0;i<5;i++)waiting[i]=in.readDouble();
      short[] blocks=new short[count];byte[] data=new byte[count];
      for(int i=0;i<count;i++){blocks[i]=in.readShort();data[i]=in.readByte();}
      return new ArenaMap(file.getName().replace(".arena",""),title,w,h,d,blocks,data,spawns,waiting);
    }
  }

  Location spawn(World world,int index) {
    double[] s=spawns[index]; return new Location(world,s[0],32+s[1],s[2],(float)s[3],(float)s[4]);
  }
  Location waiting(World world) {
    double[] s=waiting;return new Location(world,s[0],32+s[1],s[2],(float)s[3],(float)s[4]);
  }
  boolean contains(Location at) {
    return at.getX()>=0 && at.getX()<width && at.getY()>=32 && at.getY()<32+height
        && at.getZ()>=0 && at.getZ()<depth;
  }
}
