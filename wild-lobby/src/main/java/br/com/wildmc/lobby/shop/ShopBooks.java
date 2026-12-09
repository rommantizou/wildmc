package br.com.wildmc.lobby.shop;

import br.com.wildmc.lobby.WildLobbyPlugin;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.md_5.bungee.api.chat.*;
import net.md_5.bungee.chat.ComponentSerializer;
import net.minecraft.server.v1_8_R3.*;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.craftbukkit.v1_8_R3.inventory.CraftItemStack;
import org.bukkit.entity.Player;

final class ShopBooks {
  private final WildLobbyPlugin plugin;

  ShopBooks(WildLobbyPlugin plugin) {
    this.plugin = plugin;
  }

  private List<String> pages(String rank) {
    if (rank.equals("native"))
      return Collections.singletonList(
          "§aNATIVE|§a✔ §0Voar no Lobby;\n"
              + "§a✔ §0Criar clans;\n"
              + "§a✔ §0Limite de\n"
              + "membros no clan: 16;\n"
              + "§a✔ §0Skin customizada;\n"
              + "§a✔ §0Acessar o\n"
              + "servidor mesmo lotado.");
    if (rank.equals("wild"))
      return Arrays.asList(
          "§6WILD|§a✔ §0Anunciar\n"
              + "entrada no Lobby;\n"
              + "§a✔ §0Voar no Lobby;\n"
              + "§a✔ §0Criar clans;\n"
              + "§a✔ §0Skin customizada;\n"
              + "§a✔ §0Acessar o\n"
              + "servidor mesmo lotado;\n"
              + "§a✔ §0Cosméticos\n"
              + "exclusivos;",
          "|§a✔ §0Medalhas\n"
              + "exclusivas;\n"
              + "§a✔ §0Customizar\n"
              + "arena do Gladiator\n"
              + "(HG);\n"
              + "§a✔ §0Renascer ou\n"
              + "entrar antes dos 5m\n"
              + "(HG);\n"
              + "§a✔ §0Customizar\n"
              + "mensagem de entrada;\n"
              + "§a✔ §0Espectar partidas;\n"
              + "§a✔ §0Acesso a todos\n"
              + "os kits;");
    return Arrays.asList(
        "§cSAVAGE|§a✔ §0A cada mês de\n"
            + "assinatura decorrido,\n"
            + "você libera uma cor\n"
            + "nova da tag;\n"
            + "§a✔ §0Crie salas e\n"
            + "eventos\n"
            + "customizados(a);\n"
            + "§a✔ §0Se camufle com o\n"
            + "/nick;\n"
            + "§a✔ §0Cosméticos\n"
            + "exclusivos;\n"
            + "§a✔ §0Tudo do §6WILD §0e",
        "|§0inferior.");
  }

  void open(Player player, String rank) {
    org.bukkit.inventory.ItemStack item = new org.bukkit.inventory.ItemStack(Material.WRITTEN_BOOK);
    ItemStack book = CraftItemStack.asNMSCopy(item);
    NBTTagCompound tag = new NBTTagCompound();
    tag.setString("title", "Vantagens do " + rank);
    tag.setString("author", "WildMC");
    NBTTagList pages = new NBTTagList();
    for (String page : pages(rank)) {
      String[] parts = page.split("\\|", 2);
      List<BaseComponent> content = new ArrayList<>();
      if (!parts[0].isEmpty()) {
        content.addAll(Arrays.asList(TextComponent.fromLegacyText("§4[       " + parts[0] + " ")));
        TextComponent close = new TextComponent("(X)");
        close.setColor(net.md_5.bungee.api.ChatColor.RED);
        close.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/loja"));
        content.add(close);
        content.add(new TextComponent("\n§4[\n"));
      }
      String[] lines = parts[1].split("\n");
      for (String line : lines)
        content.addAll(Arrays.asList(TextComponent.fromLegacyText("§4[ §0" + line + "\n")));
      int used = lines.length + (parts[0].isEmpty() ? 0 : 2);
      while (used++ < 14) content.addAll(Arrays.asList(TextComponent.fromLegacyText("§4[\n")));
      pages.add(
          new NBTTagString(ComponentSerializer.toString(content.toArray(new BaseComponent[0]))));
    }
    tag.set("pages", pages);
    book.setTag(tag);
    player.closeInventory();
    Bukkit.getScheduler()
        .runTask(
            plugin,
            () -> {
              if (!player.isOnline()) return;
              EntityPlayer handle = ((CraftPlayer) player).getHandle();
              handle.playerConnection.sendPacket(
                  new PacketPlayOutSetSlot(0, 36 + player.getInventory().getHeldItemSlot(), book));
              handle.playerConnection.sendPacket(
                  new PacketPlayOutCustomPayload(
                      "MC|BOpen", new PacketDataSerializer(Unpooled.buffer(0))));
              Bukkit.getScheduler()
                  .runTaskLater(
                      plugin,
                      () -> {
                        if (player.isOnline()) player.updateInventory();
                      },
                      2L);
            });
  }
}
