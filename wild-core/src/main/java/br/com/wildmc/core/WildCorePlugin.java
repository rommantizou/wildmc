package br.com.wildmc.core;

import br.com.wildmc.core.database.DatabaseManager;
import br.com.wildmc.core.service.ServiceRegistry;
import org.bukkit.plugin.java.JavaPlugin;

public final class WildCorePlugin extends JavaPlugin {
  private org.bukkit.configuration.file.FileConfiguration utf8Config;

  @Override
  public org.bukkit.configuration.file.FileConfiguration getConfig() {
    if (utf8Config == null) reloadConfig();
    return utf8Config;
  }

  @Override
  public void reloadConfig() {
    org.bukkit.configuration.file.YamlConfiguration loaded =
        new org.bukkit.configuration.file.YamlConfiguration();
    java.io.File file = new java.io.File(getDataFolder(), "config.yml");
    try {
      if (file.exists()) {
        try (java.io.Reader reader =
            new java.io.InputStreamReader(
                new java.io.FileInputStream(file), java.nio.charset.StandardCharsets.UTF_8)) {
          loaded.load(reader);
        }
      }
      try (java.io.Reader defaults =
          new java.io.InputStreamReader(
              getResource("config.yml"), java.nio.charset.StandardCharsets.UTF_8)) {
        loaded.setDefaults(
            org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(defaults));
      }
    } catch (Exception exception) {
      throw new IllegalStateException("Falha ao ler config.yml em UTF-8", exception);
    }
    utf8Config = loaded;
  }

  private DatabaseManager database;
  private ServiceRegistry services;
  private br.com.wildmc.core.shop.ShopService shop;

  @Override
  public void onLoad() {
    saveDefaultConfig();
    services = new ServiceRegistry();
  }

  @Override
  public void onEnable() {
    try {
      database = new DatabaseManager(this);
      database.connect();
      database.initializeSchema();
      services.register(DatabaseManager.class, database);
      services.register(
          br.com.wildmc.core.service.PlayerSuffixService.class,
          new br.com.wildmc.core.service.PlayerSuffixService());
      services.register(
          br.com.wildmc.core.service.PlayerDataService.class,
          new br.com.wildmc.core.service.PlayerDataService(this));
      new br.com.wildmc.core.service.InitialSkinService(this);
      shop = new br.com.wildmc.core.shop.ShopService(this);
      services.register(br.com.wildmc.core.shop.ShopService.class, shop);
      shop.start();
      new br.com.wildmc.core.service.PartyBridge(this).start();
      new br.com.wildmc.core.service.TabService(this).start();
      new br.com.wildmc.core.service.BossBarService(this).start();
      new br.com.wildmc.core.service.BroadcastService(this).start();
      org.bukkit.command.CommandMap commandMap =
          (org.bukkit.command.CommandMap)
              getServer().getClass().getMethod("getCommandMap").invoke(getServer());
      getServer()
          .getPluginManager()
          .registerEvents(new br.com.wildmc.core.listener.CommandErrorListener(commandMap), this);
      services.register(br.com.wildmc.core.service.RankService.class, player -> "§7Membro");
      br.com.wildmc.core.service.TagService tags = new br.com.wildmc.core.service.TagService(this);
      services.register(br.com.wildmc.core.service.TagService.class, tags);
      tags.start();
      Class.forName("org.spigotmc.SpigotConfig").getField("tabComplete").setInt(null, 0);
      if (getConfig().getBoolean("features.disable-achievements", true)) {
        getServer()
            .getPluginManager()
            .registerEvents(new br.com.wildmc.core.listener.AchievementListener(), this);
      }
      getLogger().info("wild-core iniciado. Banco de dados conectado.");
    } catch (Exception exception) {
      getLogger().severe("Não foi possível iniciar o wild-core. O servidor será desligado.");
      getLogger().severe(exception.getMessage());
      getServer().getPluginManager().disablePlugin(this);
      getServer().shutdown();
    }
  }

  @Override
  public void onDisable() {
    if (shop != null) shop.close();
    if (database != null) {
      database.close();
    }
  }

  public DatabaseManager database() {
    requireEnabled();
    return database;
  }

  public ServiceRegistry services() {
    requireEnabled();
    return services;
  }

  private void requireEnabled() {
    if (!isEnabled()) {
      throw new IllegalStateException("wild-core não está habilitado.");
    }
  }
}
