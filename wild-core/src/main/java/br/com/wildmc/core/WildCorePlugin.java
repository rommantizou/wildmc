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
  private br.com.wildmc.core.service.data.PlayerDataService playerData;
  private br.com.wildmc.core.service.skin.SkinService skins;
  private br.com.wildmc.core.service.tag.TagService tags;
  private br.com.wildmc.platform.entity.SharedEntities entities;
  private br.com.wildmc.core.service.permission.OperatorService operators;
  private br.com.wildmc.core.service.clan.ClanService clans;
  private br.com.wildmc.core.service.rank.XpService xp;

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
      operators = new br.com.wildmc.core.service.permission.OperatorService(this);
      services.register(br.com.wildmc.core.service.permission.OperatorService.class, operators);
      operators.start();
      services.register(
          br.com.wildmc.core.service.tag.PlayerSuffixService.class,
          new br.com.wildmc.core.service.tag.PlayerSuffixService());
      playerData = new br.com.wildmc.core.service.data.PlayerDataService(this);
      services.register(br.com.wildmc.core.service.data.PlayerDataService.class, playerData);
      new br.com.wildmc.core.service.data.DataTransferListener(this, playerData);
      xp = new br.com.wildmc.core.service.rank.XpService(this);
      services.register(br.com.wildmc.core.service.rank.XpService.class, xp);
      xp.start();
      skins = new br.com.wildmc.core.service.skin.SkinService(this);
      services.register(br.com.wildmc.core.service.skin.SkinService.class, skins);
      entities = new br.com.wildmc.platform.entity.SharedEntities(this);
      services.register(br.com.wildmc.platform.entity.SharedEntities.class, entities);
      shop = new br.com.wildmc.core.shop.ShopService(this);
      services.register(br.com.wildmc.core.shop.ShopService.class, shop);
      shop.start();
      clans = new br.com.wildmc.core.service.clan.ClanService(this);
      services.register(br.com.wildmc.core.service.clan.ClanService.class, clans);
      clans.start();
      new br.com.wildmc.core.service.party.PartyBridge(this).start();
      new br.com.wildmc.core.service.display.TabService(this).start();
      new br.com.wildmc.core.service.display.BossBarService(this).start();
      new br.com.wildmc.core.service.broadcast.BroadcastService(this).start();
      org.bukkit.command.CommandMap commandMap =
          (org.bukkit.command.CommandMap)
              getServer().getClass().getMethod("getCommandMap").invoke(getServer());
      getServer()
          .getPluginManager()
          .registerEvents(new br.com.wildmc.core.listener.CommandErrorListener(commandMap), this);
      services.register(br.com.wildmc.core.service.tag.RankService.class, player -> "§7Membro");
      tags = new br.com.wildmc.core.service.tag.TagService(this);
      services.register(br.com.wildmc.core.service.tag.TagService.class, tags);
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
    if (xp != null) xp.close();
    if (clans != null) clans.close();
    if (operators != null) operators.close();
    if (entities != null) entities.close();
    if (tags != null) tags.close();
    if (skins != null) skins.close();
    if (shop != null) shop.close();
    if (playerData != null) {
      try {
        playerData.close();
      } catch (RuntimeException exception) {
        getLogger()
            .log(
                java.util.logging.Level.SEVERE,
                "Há dados de jogadores que não foram gravados.",
                exception);
      }
    }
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
