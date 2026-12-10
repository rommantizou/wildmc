package br.com.wildmc.duels.gladiator;

import org.bukkit.configuration.file.YamlConfiguration;

public final class GladiatorResult {
  private GladiatorResult() {}
  public static void apply(YamlConfiguration profile,boolean won,long elo) {
    apply(profile,"gladiator",won,elo);
  }
  public static void apply(YamlConfiguration profile,String mode,boolean won,long elo) {
    String path="stats.duels."+mode+".";
    profile.set(path+(won?"wins":"losses"),profile.getLong(path+(won?"wins":"losses"))+1);
    profile.set(path+"winstreak",won?profile.getLong(path+"winstreak")+1:0);
    profile.set(path+"elo",Math.addExact(profile.getLong(path+"elo"),won?elo:-elo));
  }
}
