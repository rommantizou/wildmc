package br.com.wildmc.platform.entity;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import java.lang.reflect.Field;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import net.minecraft.server.v1_8_R3.PacketPlayInUseEntity;

final class EntityPacketHandler extends ChannelInboundHandlerAdapter {
  private static final Field ENTITY_ID;

  static {
    try {
      ENTITY_ID = PacketPlayInUseEntity.class.getDeclaredField("a");
      ENTITY_ID.setAccessible(true);
    } catch (ReflectiveOperationException exception) {
      throw new ExceptionInInitializerError(exception);
    }
  }

  private final IntPredicate owns;
  private final IntConsumer click;

  EntityPacketHandler(IntPredicate owns, IntConsumer click) {
    this.owns = owns;
    this.click = click;
  }

  @Override
  public void channelRead(ChannelHandlerContext context, Object packet) throws Exception {
    if (packet instanceof PacketPlayInUseEntity) {
      int id = ENTITY_ID.getInt(packet);
      if (owns.test(id)) {
        click.accept(id);
        return;
      }
    }
    context.fireChannelRead(packet);
  }
}
