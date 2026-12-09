package br.com.wildmc.academy.menu;

import org.bukkit.Material;

final class ArenaBuildCatalog {
  private ArenaBuildCatalog() {}

  static final String[] KIT_NAMES = {
    "Nenhum",
    "Anchor",
    "AutoBowl",
    "Boxer",
    "Fireman",
    "Fisherman",
    "Magic",
    "Monk",
    "Neo",
    "Ninja",
    "Poseidon",
    "Scout",
    "Snail",
    "Spider",
    "Viper"
  };
  static final Material[] KIT_ICONS = {
    Material.BARRIER,
    Material.ANVIL,
    Material.BOWL,
    Material.STONE_SWORD,
    Material.LAVA_BUCKET,
    Material.FISHING_ROD,
    Material.DIAMOND_HOE,
    Material.BLAZE_ROD,
    Material.ARROW,
    Material.EMERALD,
    Material.WATER_BUCKET,
    Material.POTION,
    Material.SOUL_SAND,
    Material.WEB,
    Material.SPIDER_EYE
  };
  static final String[][] KIT_DESCRIPTIONS = {
    {"Kit sem habilidade."},
    {"Não dê nem receba knockback."},
    {"Junte seus potes automaticamente", "ao tomar sopas."},
    {"Receba menos dano."},
    {"Não receba nenhum dano de fogo."},
    {"Pesque seus oponentes."},
    {
      "Seja um verdadeiro mestre das",
      "poções!",
      "",
      "Tenha o poder de lançar poções",
      "incríveis que podem ajudar",
      "te ajudar e prejudicar seus",
      "inimigos.",
      "",
      "Com o clique do botão esquerdo,",
      "você pode lançar poções §cruins",
      "para causar estragos em seus",
      "inimigos, e com o botão direito,",
      "poções §aboas §7para te fortalecer",
      "para a batalha."
    },
    {"Desarme seus oponentes."},
    {"Seja imune à projéteis, e aos", "kits Anchor, Gladiator e Ninja."},
    {"Teleporte-se até os seus oponentes."},
    {"Fique mais forte ao entrar", "na água."},
    {"Ganhe efeito de velocidade", "ao tomar sua poção energética."},
    {"Deixe seus oponentes lentos."},
    {
      "Conheça o poder aracnídeo!",
      "",
      "Você poderá prender seus inimigos",
      "em teias pegajosas, tornando-os",
      "vulneráveis ao seu ataque.",
      "",
      "Além disso, as teias podem",
      "ser usadas para criar estratégias",
      "de fuga.",
      "",
      "E se você tiver a oportunidade",
      "de \"trapar\" seus inimigos na",
      "Obsidian, as teias podem ser",
      "especialmente úteis para prender",
      "seus adversários e torná-los",
      "presas fáceis!"
    },
    {"Envenene oponentes até a morte."}
  };
}
