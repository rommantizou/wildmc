package br.com.wildmc.core.database;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import org.bukkit.plugin.java.JavaPlugin;
import org.mariadb.jdbc.MariaDbPoolDataSource;

public final class DatabaseManager {
  private final JavaPlugin plugin;
  private MariaDbPoolDataSource pool;

  public DatabaseManager(JavaPlugin plugin) {
    this.plugin = plugin;
  }

  public void connect() throws SQLException {
    String host = plugin.getConfig().getString("database.host", "localhost");
    int port = plugin.getConfig().getInt("database.port", 3306);
    String name = plugin.getConfig().getString("database.name", "wildmc");
    String username =
        environment(
            "WILD_DB_USERNAME", plugin.getConfig().getString("database.username", "wildmc"));
    String password =
        environment("WILD_DB_PASSWORD", plugin.getConfig().getString("database.password", ""));
    boolean useSsl = plugin.getConfig().getBoolean("database.use-ssl", false);
    int size = Math.max(2, Math.min(32, plugin.getConfig().getInt("database.pool-size", 8)));

    String url =
        "jdbc:mariadb://"
            + host
            + ":"
            + port
            + "/"
            + name
            + "?useSsl="
            + useSsl
            + "&useUnicode=true"
            + "&characterEncoding=utf8mb4&minPoolSize=0&maxPoolSize="
            + size
            + "&connectTimeout=5000&socketTimeout=15000";
    MariaDbPoolDataSource opened = new MariaDbPoolDataSource();
    try {
      opened.setUser(username);
      opened.setPassword(password);
      opened.setUrl(url);
      try (Connection connection = opened.getConnection()) {
        if (!connection.isValid(5)) throw new SQLException("Banco de dados indisponível.");
      }
      pool = opened;
    } catch (SQLException | RuntimeException exception) {
      opened.close();
      throw exception;
    }
  }

  public Connection openConnection() throws SQLException {
    if (pool == null) throw new SQLException("Banco de dados não conectado.");
    return pool.getConnection();
  }

  public void initializeSchema() throws SQLException {
    try (Connection connection = openConnection();
        Statement statement = connection.createStatement()) {
      statement.executeUpdate(
          "CREATE TABLE IF NOT EXISTS wild_players (uuid VARCHAR(36) PRIMARY KEY, name VARCHAR(16)"
              + " NOT NULL, first_seen BIGINT NOT NULL, last_seen BIGINT NOT NULL)");
    }
  }

  private String environment(String name, String fallback) {
    String value = System.getenv(name);
    return value == null ? fallback : value;
  }

  @Deprecated
  public Connection connection() {
    try {
      return openConnection();
    } catch (SQLException exception) {
      throw new IllegalStateException("Banco de dados indisponível.", exception);
    }
  }

  public void close() {
    if (pool != null) {
      pool.close();
      pool = null;
    }
  }
}
