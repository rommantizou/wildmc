package br.com.wildmc.platform.network;

import java.sql.*;
import java.util.*;

public final class HgRoomDirectory {
  public interface Connections {
    Connection open() throws SQLException;
  }

  private final Connections connections;
  private volatile boolean initialized;

  public HgRoomDirectory(Connections connections) {
    this.connections = connections;
  }

  public synchronized void initialize() throws SQLException {
    if (initialized) return;
    try (Connection db = connections.open();
        Statement sql = db.createStatement()) {
      sql.executeUpdate(
          "CREATE TABLE IF NOT EXISTS wild_hg_rooms (room_id INT PRIMARY KEY, server_name"
              + " VARCHAR(64) NOT NULL, state VARCHAR(20) NOT NULL, players INT NOT NULL, capacity"
              + " INT NOT NULL, updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE"
              + " CURRENT_TIMESTAMP)");
    }
    initialized = true;
  }

  public void publish(int id, String server, String state, int players, int capacity)
      throws SQLException {
    try (Connection db = connections.open();
        PreparedStatement sql =
            db.prepareStatement(
                "INSERT INTO wild_hg_rooms(room_id,server_name,state,players,capacity)"
                    + " VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE"
                    + " server_name=VALUES(server_name),state=VALUES(state),players=VALUES(players),capacity=VALUES(capacity),updated_at=CURRENT_TIMESTAMP")) {
      sql.setInt(1, id);
      sql.setString(2, server);
      sql.setString(3, state);
      sql.setInt(4, players);
      sql.setInt(5, capacity);
      sql.executeUpdate();
    }
  }

  public List<Room> rooms() throws SQLException {
    List<Room> rooms = new ArrayList<>();
    try (Connection db = connections.open();
        Statement sql = db.createStatement();
        ResultSet rows =
            sql.executeQuery(
                "SELECT room_id,server_name,state,players,capacity FROM wild_hg_rooms WHERE"
                    + " updated_at >= CURRENT_TIMESTAMP - INTERVAL 10 SECOND ORDER BY room_id")) {
      while (rows.next())
        rooms.add(
            new Room(
                rows.getInt(1),
                rows.getString(2),
                rows.getString(3),
                rows.getInt(4),
                rows.getInt(5)));
    }
    return rooms;
  }

  public static Room quick(List<Room> rooms) {
    return rooms.stream()
        .filter(Room::available)
        .max(Comparator.comparingInt((Room r) -> r.players).thenComparingInt(r -> -r.id))
        .orElse(null);
  }

  public static final class Room {
    public final int id, players, capacity;
    public final String server, state;

    public Room(int id, String server, String state, int players, int capacity) {
      this.id = id;
      this.server = server;
      this.state = state;
      this.players = players;
      this.capacity = capacity;
    }

    public boolean available() {
      return state.equals("WAITING") && players >= 0 && capacity > players;
    }
  }
}
