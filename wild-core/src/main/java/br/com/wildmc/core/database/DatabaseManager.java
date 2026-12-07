package br.com.wildmc.core.database;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;
import org.bukkit.plugin.java.JavaPlugin;

public final class DatabaseManager {
  private final JavaPlugin plugin;
  private Connection connection;

  public DatabaseManager(JavaPlugin plugin) {
    this.plugin = plugin;
  }

  public void connect() throws SQLException {
    connection = openConnection();
  }

  public Connection openConnection() throws SQLException {
    String host = plugin.getConfig().getString("database.host", "localhost");
    int port = plugin.getConfig().getInt("database.port", 3306);
    String name = plugin.getConfig().getString("database.name", "wildmc");
    String username =
        environment(
            "WILD_DB_USERNAME", plugin.getConfig().getString("database.username", "wildmc"));
    String password =
        environment("WILD_DB_PASSWORD", plugin.getConfig().getString("database.password", ""));
    boolean useSsl = plugin.getConfig().getBoolean("database.use-ssl", false);
    boolean autoReconnect = plugin.getConfig().getBoolean("database.auto-reconnect", true);

    String url =
        "jdbc:mariadb://"
            + host
            + ":"
            + port
            + "/"
            + name
            + "?useSsl="
            + useSsl
            + "&autoReconnect="
            + autoReconnect
            + "&useUnicode=true"
            + "&characterEncoding=utf8mb4";
    Properties credentials = new Properties();
    credentials.setProperty("user", username);
    credentials.setProperty("password", password);
    Connection opened = new org.mariadb.jdbc.Driver().connect(url, credentials);
    if (opened == null) {
      throw new SQLException("O driver MariaDB recusou a URL de conexao.");
    }
    return opened;
  }

  public void initializeSchema() throws SQLException {
    try (Statement statement = connection.createStatement()) {
      statement.executeUpdate(
          "CREATE TABLE IF NOT EXISTS wild_players (uuid VARCHAR(36) PRIMARY KEY, name VARCHAR(16)"
              + " NOT NULL, first_seen BIGINT NOT NULL, last_seen BIGINT NOT NULL)");
    }
  }

  private String environment(String name, String fallback) {
    String value = System.getenv(name);
    return value == null ? fallback : value;
  }

  public Connection connection() {
    if (connection == null) {
      throw new IllegalStateException("Banco de dados não conectado.");
    }
    return connection;
  }

  public void close() {
    if (connection != null) {
      try {
        connection.close();
      } catch (SQLException exception) {
        plugin.getLogger().warning("Erro ao fechar o banco de dados: " + exception.getMessage());
      }
    }
  }
}
