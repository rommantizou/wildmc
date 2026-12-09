package br.com.wildmc.academy.damage;

import static br.com.wildmc.platform.menu.MenuItems.item;

import br.com.wildmc.academy.WildAcademy;
import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.data.PlayerDataService;
import java.util.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;

public final class DamageMenus implements Listener {
  private final PlayerDataService shared;
  private final double[] frequencies = {0.1, 0.25, 0.5, 0.75, 1.0, 1.5};
  private final double[] damages = DamageSettings.HEARTS;
  private final String[] levels = {
    "§2Pacífico", "§aFácil", "§eMédio", "§cDifícil", "§5Muito Difícil", "§4Extremo"
  };

  public DamageMenus(WildAcademy plugin) {
    shared =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(PlayerDataService.class);
    Bukkit.getPluginManager().registerEvents(this, plugin);
  }

  public void open(Player player) {
    render(player, shared.get(player.getUniqueId(), "damage"));
  }

  private void render(Player player, YamlConfiguration settings) {
    DamageSettings validated = new DamageSettings(settings);
    Menu menu = new Menu(settings);
    Inventory inv = menu.inventory;
    inv.setItem(
        10,
        item(
            Material.WATCH,
            0,
            "§aFrequência",
            "§7Intervalo entre cada dano.",
            "",
            "§fAtual: §a" + validated.frequency + "s",
            "",
            "§eClique para alterar."));
    int level = validated.level;
    inv.setItem(
        11,
        item(
            Material.INK_SACK,
            1,
            "§aNível de dano",
            "§7Quantidade de dano recebida.",
            "",
            "§fAtual: " + levels[level],
            "§fDano: §c" + damages[level] + " ♥",
            "",
            "§eClique para alterar."));
    inv.setItem(
        19,
        item(
            Material.ITEM_FRAME,
            0,
            "§aRecraft",
            "§7Tipo de recraft entregue no treino.",
            "",
            "§fAtual: §a" + (settings.getBoolean("cocoa") ? "Cacau" : "Cogumelo"),
            "",
            "§eClique para alterar."));
    List<String> records = new ArrayList<>(Arrays.asList("§7Maior tempo em cada nível.", ""));
    for (int i = 0; i < levels.length; i++)
      records.add(levels[i] + "§7: " + settings.getString("records." + i, "Nenhum"));
    inv.setItem(20, item(Material.BOOK, 0, "§aRecordes", records.toArray(new String[0])));
    toggle(
        inv,
        settings,
        13,
        22,
        "armor",
        Material.IRON_CHESTPLATE,
        0,
        "Armadura",
        "Armadura de ferro usada no treino.",
        "Com Armadura",
        "Sem Armadura");
    toggle(
        inv,
        settings,
        14,
        23,
        "drops",
        Material.WOOD_SPADE,
        0,
        "Drops",
        "Pás caem ao seu redor durante o treino.",
        "Ativado",
        "Desativado");
    toggle(
        inv,
        settings,
        15,
        24,
        "wither",
        Material.SKULL_ITEM,
        1,
        "Wither",
        "Aplica o efeito Wither durante o treino.",
        "Ativado",
        "Desativado");
    toggle(
        inv,
        settings,
        16,
        25,
        "full",
        Material.CHEST,
        0,
        "Inventário cheio",
        "Preenche todo o inventário com recraft.",
        "Ativado",
        "Desativado");
    player.openInventory(inv);
  }

  private void toggle(
      Inventory inv,
      YamlConfiguration settings,
      int slot,
      int indicator,
      String key,
      Material icon,
      int data,
      String name,
      String description,
      String on,
      String off) {
    boolean active = settings.getBoolean(key);
    String value = active ? on : off;
    inv.setItem(
        slot,
        item(
            icon,
            data,
            (active ? "§a" : "§c") + name,
            "§7" + description,
            "",
            "§f"
                + (key.equals("armor") ? "Atual: §a" : "Estado: " + (active ? "§a" : "§c"))
                + value,
            "",
            "§eClique para "
                + (key.equals("armor") ? "alternar" : active ? "desativar" : "ativar")
                + "."));
    inv.setItem(
        indicator,
        item(
            Material.INK_SACK,
            active ? 10 : 8,
            (active ? "§a" : "§c") + value,
            "§eClique para alternar."));
  }

  private void submenu(Player player, YamlConfiguration settings, String type) {
    DamageSettings validated = new DamageSettings(settings);
    Menu menu = new Menu(settings, type);
    int level = validated.level;
    if (type.equals("frequency")) {
      for (int i = 0; i < frequencies.length; i++) {
        boolean selected = Double.compare(validated.frequency, frequencies[i]) == 0;
        String value = i == 0 ? "0.1s" : String.format(Locale.ROOT, "%.2fs", frequencies[i]);
        ItemStack entry =
            item(
                selected ? Material.DIAMOND_SWORD : Material.IRON_SWORD,
                0,
                (selected ? "§a" : "§e") + value,
                "§7Receba dano a cada " + value + ".",
                "",
                "§fDano: §c" + damages[level] + " ♥",
                "",
                selected ? "§aSelecionado." : "§eClique para selecionar.");
        entry.setAmount(i + 1);
        menu.inventory.setItem(10 + i, entry);
      }
    } else if (type.equals("level")) {
      int[] colors = {5, 0, 4, 1, 10, 14};
      for (int i = 0; i < levels.length; i++) {
        ItemStack entry =
            item(
                Material.STAINED_GLASS_PANE,
                colors[i],
                levels[i],
                "§fDano: §c" + damages[i] + " ♥",
                "§fRecorde: §7" + settings.getString("records." + i, "Nenhum"),
                "",
                i == level ? "§aSelecionado." : "§eClique para selecionar.");
        if (i == level) {
          entry.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.DURABILITY, 1);
          ItemMeta meta = entry.getItemMeta();
          meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
          entry.setItemMeta(meta);
        }
        menu.inventory.setItem(10 + i, entry);
      }
    } else {
      boolean cocoa = settings.getBoolean("cocoa");
      menu.inventory.setItem(
          12,
          item(
              Material.INK_SACK,
              3,
              "§aCocoa",
              cocoa ? "§aSelecionado." : "§eClique para selecionar."));
      menu.inventory.setItem(
          14,
          item(
              Material.RED_MUSHROOM,
              0,
              "§aCogumelo",
              !cocoa ? "§aSelecionado." : "§eClique para selecionar."));
    }
    menu.inventory.setItem(22, item(Material.ARROW, 0, "§aVoltar"));
    player.openInventory(menu.inventory);
  }

  @EventHandler
  public void click(InventoryClickEvent event) {
    if (!(event.getView().getTopInventory().getHolder() instanceof Menu)) return;
    event.setCancelled(true);
    int slot = event.getRawSlot();
    Menu menu = (Menu) event.getView().getTopInventory().getHolder();
    YamlConfiguration s = menu.settings;
    Player player = (Player) event.getWhoClicked();
    if (!menu.type.equals("main")) {
      if (slot == 22) {
        render(player, s);
        return;
      }
      if (menu.type.equals("frequency") && slot >= 10 && slot <= 15)
        s.set("frequency", frequencies[slot - 10]);
      else if (menu.type.equals("level") && slot >= 10 && slot <= 15) s.set("level", slot - 10);
      else if (menu.type.equals("recraft") && (slot == 12 || slot == 14))
        s.set("cocoa", slot == 12);
      else return;
      String changed =
          menu.type.equals("frequency")
              ? "frequency"
              : menu.type.equals("level") ? "level" : "cocoa";
      shared.set(player.getUniqueId(), "damage", changed, s.get(changed));
      submenu(player, s, menu.type);
      return;
    }
    if (slot == 10) {
      submenu(player, s, "frequency");
      return;
    } else if (slot == 11) {
      submenu(player, s, "level");
      return;
    } else if (slot == 19) {
      submenu(player, s, "recraft");
      return;
    } else {
      String key =
          slot == 13 || slot == 22
              ? "armor"
              : slot == 14 || slot == 23
                  ? "drops"
                  : slot == 15 || slot == 24 ? "wither" : slot == 16 || slot == 25 ? "full" : null;
      if (key == null) return;
      s.set(key, !s.getBoolean(key));
      shared.set(player.getUniqueId(), "damage", key, s.getBoolean(key));
    }
    render(player, s);
  }

  @EventHandler
  public void drag(InventoryDragEvent event) {
    if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
  }

  private static final class Menu implements InventoryHolder {
    final YamlConfiguration settings;
    final Inventory inventory;
    final String type;

    Menu(YamlConfiguration settings) {
      this(settings, "main");
    }

    Menu(YamlConfiguration settings, String type) {
      this.settings = settings;
      this.type = type;
      inventory =
          Bukkit.createInventory(
              this,
              type.equals("main") ? 36 : 27,
              type.equals("main")
                  ? "Configurar Damage"
                  : type.equals("frequency")
                      ? "Damage: Frequência"
                      : type.equals("level") ? "Damage: Nível de dano" : "Damage: Recraft");
    }

    public Inventory getInventory() {
      return inventory;
    }
  }
}
