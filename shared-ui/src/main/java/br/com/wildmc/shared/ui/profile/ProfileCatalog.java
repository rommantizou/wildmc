package br.com.wildmc.shared.ui.profile;

import org.bukkit.Material;

final class ProfileCatalog {
  private ProfileCatalog() {}

  static final String[] PREFERENCE_KEYS = {
    "chat", "private-messages", "statistics", "extra-info", "clan-tag", "join-announcement"
  };
  static final String[] PREFERENCE_NAMES = {
    "Bate-papo",
    "Mensagens privadas",
    "Visibilidade de estatísticas",
    "Informações extras",
    "Exibir Tag do Clan",
    "Anunciar ao entrar no lobby"
  };
  static final Material[] PREFERENCE_ICONS = {
    Material.BOOK_AND_QUILL,
    Material.SIGN,
    Material.HOPPER,
    Material.PAPER,
    Material.NAME_TAG,
    Material.NOTE_BLOCK
  };
  static final String[][] PREFERENCE_LORE = {
    {"Visualize o bate-papo geral."},
    {"Permita o recebimento de mensagens", "privadas."},
    {"Permita outros jogadores olharem", "as suas estatísticas."},
    {
      "Visualizar informações extras",
      "como a vida recuperada ao tomar",
      "uma sopa e o tempo de recarga",
      "dos kits e itens especiais."
    },
    {"Exibe ou oculta sua tag do", "clan."},
    {"Anuncia sua entrada no lobby."}
  };
  static final String[] SKIN_NAMES = {
    "AlyssonB",
    "Biel",
    "BlackoutZ",
    "Crowley",
    "Daaarkey",
    "DoutorBiscoito",
    "Fabio",
    "JacksterPvP",
    "LKPVP",
    "Maath",
    "Navegando",
    "Neoxgamer_",
    "Ninxzz",
    "Plasmah",
    "PomboPomboPombo",
    "ReFleTz",
    "SpectroPlayer",
    "Spop",
    "Spopa",
    "TheCaioX",
    "Xuump",
    "Yukirito",
    "gayzmcgee",
    "Maathzao",
    "marlindo",
    "neextyz",
    "pepeyzx",
    "v1tor"
  };
  static final String[] COLOR_NAMES = {
    "Vermelho Claro",
    "Verde Claro",
    "Amarelo",
    "Dourado",
    "Verde Escuro",
    "Rosa",
    "Roxo",
    "Azul Claro",
    "Ciano",
    "Branco",
    "Azul",
    "Azul Escuro",
    "Vermelho Escuro",
    "Preto",
    "Cinza Claro",
    "Cinza Escuro"
  };
  static final String[] COLORS = {
    "c", "a", "e", "6", "2", "d", "5", "b", "3", "f", "9", "1", "4", "0", "7", "8"
  };
  static final int[] DYES = {1, 10, 11, 14, 2, 9, 5, 12, 6, 15, 4, 4, 1, 0, 7, 8};
  static final int[] COLOR_SLOTS = {12, 13, 14, 15, 16, 21, 22, 23, 24, 25, 30, 31, 32, 33, 34, 39};
}
