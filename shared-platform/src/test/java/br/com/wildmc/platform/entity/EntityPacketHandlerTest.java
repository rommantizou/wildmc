package br.com.wildmc.platform.entity;

import static org.junit.Assert.*;

import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.v1_8_R3.PacketDataSerializer;
import net.minecraft.server.v1_8_R3.PacketPlayInUseEntity;
import org.junit.Test;

public class EntityPacketHandlerTest {
  private PacketPlayInUseEntity packet(int id, int action) throws Exception {
    PacketDataSerializer bytes = new PacketDataSerializer(Unpooled.buffer());
    bytes.b(id);
    bytes.b(action);
    if (action == 2) {
      bytes.writeFloat(0);
      bytes.writeFloat(0.1f);
      bytes.writeFloat(0);
    }
    PacketPlayInUseEntity packet = new PacketPlayInUseEntity();
    packet.a(bytes);
    bytes.release();
    return packet;
  }

  @Test
  public void leftAndBothRightClickPacketsReachTheActionBeforeVanilla() throws Exception {
    List<Integer> clicks = new ArrayList<>();
    EmbeddedChannel channel =
        new EmbeddedChannel(new EntityPacketHandler(id -> id == 91, clicks::add));
    try {
      for (int action = 0; action < 3; action++)
        assertFalse(channel.writeInbound(packet(91, action)));
      assertEquals(java.util.Arrays.asList(91, 91, 91), clicks);
      assertNull(channel.readInbound());
    } finally {
      channel.finish();
    }
  }

  @Test
  public void unrelatedNpcAndOtherPacketsContinueUnchanged() throws Exception {
    EmbeddedChannel channel =
        new EmbeddedChannel(new EntityPacketHandler(id -> id == 91, id -> fail()));
    try {
      Object npc = packet(92, 1);
      assertTrue(channel.writeInbound(npc));
      assertSame(npc, channel.readInbound());
      Object movement = new Object();
      assertTrue(channel.writeInbound(movement));
      assertSame(movement, channel.readInbound());
    } finally {
      channel.finish();
    }
  }
}
