package br.com.wildmc.duels.gladiator;

import io.netty.channel.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.BiPredicate;
import net.minecraft.server.v1_8_R3.BlockPosition;
import net.minecraft.server.v1_8_R3.PacketPlayInBlockDig;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;

/** Client-only feedback; the server block is never replaced. */
public final class ProtectedBlockFeedback implements Listener,AutoCloseable {
  private static final String HANDLER="wild_duels_block_feedback";
  private final JavaPlugin plugin;
  private final Predicate<Player> eligible;
  private final BiPredicate<Player,Block> protectedBlock;
  private final Map<UUID,BlockPosition> digging=new ConcurrentHashMap<>();
  private final Map<UUID,Location> visible=new HashMap<>();
  private final Map<UUID,Channel> channels=new HashMap<>();
  private org.bukkit.scheduler.BukkitTask task;
  public ProtectedBlockFeedback(JavaPlugin plugin,Predicate<Player> eligible){this(plugin,eligible,(player,block)->true);}
  public ProtectedBlockFeedback(JavaPlugin plugin,Predicate<Player> eligible,BiPredicate<Player,Block> protectedBlock){
    this.plugin=plugin;this.eligible=eligible;this.protectedBlock=protectedBlock;
  }
  public void start() {
    Bukkit.getPluginManager().registerEvents(this,plugin);
    for(Player player:Bukkit.getOnlinePlayers())attach(player);
    task=Bukkit.getScheduler().runTaskTimer(plugin,()->{
      for(UUID id:new ArrayList<>(visible.keySet())) {
        Player player=Bukkit.getPlayer(id);Location at=visible.get(id);
        if(player==null){visible.remove(id);digging.remove(id);continue;}
        if(!eligible.test(player)||player.getWorld()!=at.getWorld()||!protectedBlock.test(player,at.getBlock())
            ||!player.getTargetBlock((Set<Material>)null,6).getLocation().equals(at))clear(player);
      }
    },1,2);
  }
  private void attach(Player player) {
    UUID id=player.getUniqueId();Channel channel=((CraftPlayer)player).getHandle().playerConnection.networkManager.channel;
    channels.put(id,channel);
    channel.eventLoop().execute(()->{
      if(channel.pipeline().get(HANDLER)!=null)channel.pipeline().remove(HANDLER);
      channel.pipeline().addBefore("packet_handler",HANDLER,new ChannelDuplexHandler(){
        @Override public void channelRead(ChannelHandlerContext context,Object packet)throws Exception {
          if(packet instanceof PacketPlayInBlockDig) {
            PacketPlayInBlockDig dig=(PacketPlayInBlockDig)packet;BlockPosition pos=dig.a();
            if(dig.c()==PacketPlayInBlockDig.EnumPlayerDigType.START_DESTROY_BLOCK)digging.put(id,pos);
            else if(dig.c()==PacketPlayInBlockDig.EnumPlayerDigType.ABORT_DESTROY_BLOCK
                ||dig.c()==PacketPlayInBlockDig.EnumPlayerDigType.STOP_DESTROY_BLOCK) {
              digging.remove(id,pos);
              if(plugin.isEnabled())try{Bukkit.getScheduler().runTask(plugin,()->{
                Location at=visible.get(id);
                if(at!=null&&!pos.equals(digging.get(id))&&position(at).equals(pos))restore(player);
              });}catch(org.bukkit.plugin.IllegalPluginAccessException ignored){}
            }
          }
          super.channelRead(context,packet);
        }
      });
    });
  }
  private static BlockPosition position(Location at){return new BlockPosition(at.getBlockX(),at.getBlockY(),at.getBlockZ());}
  @EventHandler public void join(PlayerJoinEvent event){attach(event.getPlayer());}
  @EventHandler(priority=EventPriority.HIGHEST) public void hit(PlayerInteractEvent event) {
    Player player=event.getPlayer();Block block=event.getClickedBlock();
    if(event.getAction()!=Action.LEFT_CLICK_BLOCK||block==null||!eligible.test(player)||!protectedBlock.test(player,block))return;
    event.setCancelled(true);Location at=block.getLocation();
    // Run after Minecraft has sent its normal correction for a protected block.
    Bukkit.getScheduler().runTask(plugin,()->{
      if(!player.isOnline()||!eligible.test(player)||player.getWorld()!=at.getWorld()||!protectedBlock.test(player,at.getBlock())
          ||!position(at).equals(digging.get(player.getUniqueId())))return;
      restore(player);visible.put(player.getUniqueId(),at);
      player.sendBlockChange(at,Material.BEDROCK,(byte)0);
    });
  }
  private void restore(Player player) {
    Location at=visible.remove(player.getUniqueId());
    if(at!=null&&player.isOnline()&&player.getWorld()==at.getWorld()) {
      Block actual=at.getBlock();player.sendBlockChange(at,actual.getType(),actual.getData());
    }
  }
  public void clear(Player player){digging.remove(player.getUniqueId());restore(player);}
  @EventHandler public void changedWorld(PlayerChangedWorldEvent event){clear(event.getPlayer());}
  @EventHandler public void quit(PlayerQuitEvent event){
    UUID id=event.getPlayer().getUniqueId();clear(event.getPlayer());detach(channels.remove(id));
  }
  private void detach(Channel channel){if(channel!=null&&channel.isOpen())channel.eventLoop().execute(()->{
    if(channel.pipeline().get(HANDLER)!=null)channel.pipeline().remove(HANDLER);
  });}
  @Override public void close(){
    if(task!=null)task.cancel();
    for(Player player:Bukkit.getOnlinePlayers())clear(player);
    for(Channel channel:channels.values())detach(channel);
    channels.clear();digging.clear();visible.clear();
  }
}
