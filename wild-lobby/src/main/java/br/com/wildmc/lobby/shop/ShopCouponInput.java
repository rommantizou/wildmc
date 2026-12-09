package br.com.wildmc.lobby.shop;

import br.com.wildmc.lobby.WildLobbyPlugin;
import java.util.function.Consumer;
import net.minecraft.server.v1_8_R3.*;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;

final class ShopCouponInput implements Listener {
  private final WildLobbyPlugin plugin;

  ShopCouponInput(WildLobbyPlugin plugin) {
    this.plugin = plugin;
    Bukkit.getPluginManager().registerEvents(this, plugin);
  }

  void open(Player player, Consumer<String> submitted) {
    player.closeInventory();
    EntityPlayer handle = ((CraftPlayer) player).getHandle();
    Input input = new Input(handle, submitted);
    int id = handle.nextContainerCounter();
    handle.playerConnection.sendPacket(
        new PacketPlayOutOpenWindow(
            id, "minecraft:anvil", new ChatComponentText("Repair & Name"), 0));
    handle.activeContainer = input;
    input.windowId = id;
    org.bukkit.inventory.ItemStack paper = new org.bukkit.inventory.ItemStack(Material.PAPER);
    ItemMeta meta = paper.getItemMeta();
    meta.setDisplayName("Insira seu cupom...");
    paper.setItemMeta(meta);
    input.getBukkitView().getTopInventory().setItem(0, paper);
    input.a("Insira seu cupom...");
    input.getBukkitView().getTopInventory().setItem(2, paper.clone());
    input.addSlotListener(handle);
  }

  private static final class Input extends ContainerAnvil {
    private String text = "Insira seu cupom...";
    private final Consumer<String> submitted;
    private boolean finished;

    Input(EntityPlayer player, Consumer<String> submitted) {
      super(player.inventory, player.world, new BlockPosition(0, 0, 0), player);
      this.submitted = submitted;
    }

    @Override
    public boolean a(EntityHuman player) {
      return true;
    }

    @Override
    public void a(String text) {
      this.text = text;
      super.a(text);
    }

    @Override
    public void b(EntityHuman player) {
      getBukkitView().getTopInventory().clear();
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void click(InventoryClickEvent event) {
    Player player = (Player) event.getWhoClicked();
    Container container = ((CraftPlayer) player).getHandle().activeContainer;
    if (!(container instanceof Input)) return;
    event.setCancelled(true);
    Input input = (Input) container;
    if (event.getRawSlot() != 2 || input.finished) return;
    String text = input.text.trim();
    if (text.isEmpty() || text.equals("Insira seu cupom...")) return;
    input.finished = true;
    Bukkit.getScheduler()
        .runTask(
            plugin,
            () -> {
              if (player.isOnline()
                  && ((CraftPlayer) player).getHandle().activeContainer == input) {
                player.closeInventory();
                input.submitted.accept(text);
              }
            });
  }

  @EventHandler
  public void drag(InventoryDragEvent event) {
    if (((CraftPlayer) event.getWhoClicked()).getHandle().activeContainer instanceof Input)
      event.setCancelled(true);
  }
}
