package br.com.wildmc.duels.gladiator;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ReadyRoomTest {
  private GladiatorRooms.Room room(boolean ready,int members) {
    GladiatorRooms.Room r=new GladiatorRooms.Room(null);r.ready=ready;
    for(int i=0;i<members;i++)r.members.add(UUID.randomUUID());
    return r;
  }
  @Test public void secondPlayerJoinsWaitingOpponentInsteadOfAnotherEmptyArena() {
    GladiatorRooms.Room empty=room(true,0),waiting=room(true,1);
    assertSame(waiting,GladiatorRooms.selectReady(Arrays.asList(empty,waiting)));
  }
  @Test public void neverAssignsAPlayerToAnIncompleteFullRunningOrFinishedRoom() {
    GladiatorRooms.Room building=room(false,0),full=room(true,2),running=room(true,1),finished=room(true,0);
    running.running=true;finished.finished=true;
    assertNull(GladiatorRooms.selectReady(Arrays.asList(building,full,running,finished)));
    GladiatorRooms.Room ready=room(true,0);
    assertSame(ready,GladiatorRooms.selectReady(Arrays.asList(building,ready)));
  }
}
