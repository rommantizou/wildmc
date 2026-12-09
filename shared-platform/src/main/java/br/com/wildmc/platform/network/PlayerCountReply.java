package br.com.wildmc.platform.network;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;

public final class PlayerCountReply {
  public final String server;
  public final int players;

  private PlayerCountReply(String server, int players) {
    this.server = server;
    this.players = players;
  }

  public static PlayerCountReply read(byte[] data) throws IOException {
    DataInputStream input = new DataInputStream(new ByteArrayInputStream(data));
    if (!input.readUTF().equals("PlayerCount") || input.available() == 0) return null;
    String server = input.readUTF();
    int players = input.readInt();
    if (players < 0 || input.available() != 0)
      throw new IOException("Contagem de jogadores inválida.");
    return new PlayerCountReply(server, players);
  }
}
