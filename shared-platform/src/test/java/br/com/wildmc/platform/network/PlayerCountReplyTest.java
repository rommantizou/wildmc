package br.com.wildmc.platform.network;

import static org.junit.Assert.*;

import java.io.*;
import org.junit.Test;

public class PlayerCountReplyTest {
  private byte[] message(String sub, String server, Integer count) throws IOException {
    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    DataOutputStream output = new DataOutputStream(buffer);
    output.writeUTF(sub);
    if (server != null) output.writeUTF(server);
    if (count != null) output.writeInt(count);
    return buffer.toByteArray();
  }

  @Test
  public void decodesConfiguredServerIncludingZeroPlayers() throws Exception {
    for (int count : new int[] {0, 42}) {
      PlayerCountReply reply =
          PlayerCountReply.read(message("PlayerCount", "academy-lobby", count));
      assertEquals("academy-lobby", reply.server);
      assertEquals(count, reply.players);
    }
  }

  @Test
  public void unknownBungeeServerReplyContainsOnlySubchannelAndIsIgnored() throws Exception {
    assertNull(PlayerCountReply.read(message("PlayerCount", null, null)));
  }

  @Test
  public void unrelatedSubchannelsAreNotParsedAsCounts() throws Exception {
    assertNull(PlayerCountReply.read(message("GetServer", "lobby", null)));
  }

  @Test(expected = IOException.class)
  public void truncatedKnownServerReplyIsRejected() throws Exception {
    PlayerCountReply.read(message("PlayerCount", "lobby", null));
  }

  @Test(expected = IOException.class)
  public void negativeCountsAreRejected() throws Exception {
    PlayerCountReply.read(message("PlayerCount", "lobby", -1));
  }
}
