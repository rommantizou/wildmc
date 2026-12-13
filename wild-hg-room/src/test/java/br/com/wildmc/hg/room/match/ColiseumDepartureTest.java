package br.com.wildmc.hg.room.match;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.*;
import java.util.concurrent.atomic.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.*;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

public class ColiseumDepartureTest {
  private final World world=mock(World.class);
  private final JavaPlugin plugin=mock(JavaPlugin.class);
  private final BukkitScheduler scheduler=mock(BukkitScheduler.class);
  private final BukkitTask task=mock(BukkitTask.class);
  private final AtomicReference<Runnable> clock=new AtomicReference<>();
  private final AtomicBoolean running=new AtomicBoolean(true);
  private final Map<String,Block> blocks=new HashMap<>();

  private ColiseumDeparture departure() {
    when(world.getBlockAt(anyInt(),anyInt(),anyInt())).thenAnswer(call->{
      int x=call.getArgument(0),y=call.getArgument(1),z=call.getArgument(2);
      return blocks.computeIfAbsent(x+":"+y+":"+z,key->{
        Block block=mock(Block.class);AtomicInteger type=new AtomicInteger(107),data=new AtomicInteger();
        when(block.getWorld()).thenReturn(world);when(block.getX()).thenReturn(x);
        when(block.getY()).thenReturn(y);when(block.getZ()).thenReturn(z);
        when(block.getTypeId()).thenAnswer(ignored->type.get());
        when(block.getData()).thenAnswer(ignored->(byte)data.get());
        when(block.setTypeIdAndData(anyInt(),anyByte(),anyBoolean())).thenAnswer(args->{
          type.set(args.getArgument(0));data.set((byte)args.getArgument(1));return true;
        });
        doAnswer(args->{data.set((byte)args.getArgument(0));return null;})
            .when(block).setData(anyByte(),anyBoolean());
        return block;
      });
    });
    when(scheduler.runTaskTimer(same(plugin),any(Runnable.class),eq(20L),eq(20L)))
        .thenAnswer(call->{clock.set(call.getArgument(1));return task;});
    ColiseumDeparture departure=new ColiseumDeparture(plugin,scheduler,running::get,player->true);
    departure.prepare(world,new ColiseumDeparture.Layout(-10,10,-10,10,200,
        Collections.singletonList(new ColiseumDeparture.Opening(10,208,0,188,(byte)3))));
    return departure;
  }

  private Player player() {
    Player player=mock(Player.class);
    when(player.getUniqueId()).thenReturn(UUID.randomUUID());when(player.isOnline()).thenReturn(true);
    when(player.getLocation()).thenAnswer(ignored->new Location(world,0,208,0));
    when(player.teleport(any(Location.class))).thenReturn(true);
    return player;
  }

  private void seconds(int amount){for(int i=0;i<amount;i++)clock.get().run();}

  @Test public void opensImmediatelyWithoutTeleportingAndEjectsAtThirtySeconds() {
    ColiseumDeparture departure=departure();Player player=player();
    assertEquals(188,world.getBlockAt(10,208,0).getTypeId());
    departure.start(Collections.singletonList(player));
    assertEquals(0,world.getBlockAt(10,208,0).getTypeId());
    verify(player,never()).teleport(any(Location.class));
    seconds(29);verify(player,never()).teleport(any(Location.class));
    seconds(1);
    ArgumentCaptor<Location> destination=ArgumentCaptor.forClass(Location.class);
    verify(player).teleport(destination.capture());
    assertSame(world,destination.getValue().getWorld());
    assertTrue(destination.getValue().getX()>11);
    assertEquals(208.1,destination.getValue().getY(),.001);
    verify(player).setVelocity(argThat(vector->vector.getX()>.8&&vector.getY()>0));
    verify(task).cancel();
  }

  @Test public void voluntaryExitIsPermanentEvenIfPlayerComesBack() {
    ColiseumDeparture departure=departure();Player jumper=player(),camper=player();
    departure.start(Arrays.asList(jumper,camper));
    departure.moved(jumper,new Location(world,0,190,0));
    departure.moved(jumper,new Location(world,0,208,0));
    seconds(30);
    verify(jumper,never()).teleport(any(Location.class));
    verify(camper).teleport(any(Location.class));
  }

  @Test public void disconnectedPlayersAndFinishedRoundsAreNotEjected() {
    ColiseumDeparture departure=departure();Player player=player();
    departure.start(Collections.singletonList(player));
    when(player.isOnline()).thenReturn(false);seconds(30);
    verify(player,never()).teleport(any(Location.class));
    departure.start(Collections.singletonList(player));running.set(false);seconds(1);
    assertEquals(188,world.getBlockAt(10,208,0).getTypeId());
    verify(player,never()).teleport(any(Location.class));
  }

  @Test public void closingCancelsTimerAndClosesGates() {
    ColiseumDeparture departure=departure();Player player=player();
    departure.start(Collections.singletonList(player));departure.close();seconds(31);
    verify(task).cancel();assertEquals(188,world.getBlockAt(10,208,0).getTypeId());
    assertEquals(3,world.getBlockAt(10,208,0).getData());
    verify(player,never()).teleport(any(Location.class));
  }

  @Test public void cancelledTeleportIsRetriedInsteadOfLosingParticipant() {
    ColiseumDeparture departure=departure();Player player=player();
    when(player.teleport(any(Location.class))).thenReturn(false,true);
    departure.start(Collections.singletonList(player));seconds(30);
    verify(player,times(1)).teleport(any(Location.class));
    verify(player,never()).setVelocity(any());seconds(1);
    verify(player,times(2)).teleport(any(Location.class));verify(player).setVelocity(any());
  }

  @Test public void removesEntireWoodenFencesWithoutCreatingGatesAndRestoresOriginalBlocks() {
    int width=9,height=5,length=9;byte[] blocks=new byte[width*height*length],data=blocks.clone();
    int stride=width*length;
    blocks[4*width+8]=98;blocks[stride+4*width+8]=(byte)188;
    blocks[2*stride+4*width+8]=(byte)188;
    blocks[3*stride+4*width+8]=(byte)188;
    blocks[4*width+4]=98;blocks[stride+4*width+4]=(byte)188;
    blocks[stride+5*width+8]=107;
    blocks[stride+3*width+8]=(byte)197;
    ColiseumDeparture.Layout layout=ColiseumDeparture.Layout.fromSchematic(width,height,length,200,blocks,data);
    assertEquals(2,layout.gateCount());
    assertTrue(layout.contains(0,208,0));assertFalse(layout.contains(0,198,0));
    assertFalse(layout.contains(5.5,208,0));
    ColiseumDeparture departure=departure();
    world.getBlockAt(4,201,-1).setTypeIdAndData(197,(byte)0,false);
    departure.prepare(world,layout);
    assertEquals(188,world.getBlockAt(4,201,0).getTypeId());
    assertEquals(188,world.getBlockAt(4,202,0).getTypeId());
    assertEquals(188,world.getBlockAt(4,203,0).getTypeId());
    assertEquals(188,world.getBlockAt(0,201,0).getTypeId());
    departure.start(Collections.singletonList(player()));
    assertEquals(0,world.getBlockAt(4,201,0).getTypeId());
    assertEquals(0,world.getBlockAt(4,202,0).getTypeId());
    assertEquals(0,world.getBlockAt(4,203,0).getTypeId());
    assertEquals(0,world.getBlockAt(0,201,0).getTypeId());
    assertEquals(0,world.getBlockAt(4,201,1).getTypeId());
    assertEquals(197,world.getBlockAt(4,201,-1).getTypeId());
    departure.close();
    assertEquals(188,world.getBlockAt(4,203,0).getTypeId());
    assertEquals(188,world.getBlockAt(0,201,0).getTypeId());
    assertEquals(107,world.getBlockAt(4,201,1).getTypeId());
  }
}
