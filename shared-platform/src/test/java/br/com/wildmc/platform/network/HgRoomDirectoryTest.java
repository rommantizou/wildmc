package br.com.wildmc.platform.network;
import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;
public class HgRoomDirectoryTest {
  @Test public void quickSkipsFullClosedAndPreparingRooms(){
    HgRoomDirectory.Room waiting=new HgRoomDirectory.Room(1,"hg-room-1","WAITING",2,80);
    assertSame(waiting,HgRoomDirectory.quick(Arrays.asList(new HgRoomDirectory.Room(2,"hg-room-2","PREPARING",0,80),new HgRoomDirectory.Room(3,"hg-room-3","WAITING",80,80),new HgRoomDirectory.Room(4,"hg-room-4","CLOSED",30,80),waiting)));
  }
  @Test public void quickFillsMostPopulatedRoomAndBreaksTiesById(){
    HgRoomDirectory.Room choice=new HgRoomDirectory.Room(2,"hg-room-2","WAITING",12,80);
    assertSame(choice,HgRoomDirectory.quick(Arrays.asList(new HgRoomDirectory.Room(1,"hg-room-1","WAITING",0,80),new HgRoomDirectory.Room(3,"hg-room-3","WAITING",12,80),choice)));
  }
  @Test public void emptyOrUnavailableRoomsHaveNoQuickDestination(){assertNull(HgRoomDirectory.quick(Collections.emptyList()));assertFalse(new HgRoomDirectory.Room(1,"hg-room-1","WAITING",-1,80).available());}
}
