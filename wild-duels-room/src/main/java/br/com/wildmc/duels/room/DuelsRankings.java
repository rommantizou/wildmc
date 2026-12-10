package br.com.wildmc.duels.room;

import java.sql.*;
import java.util.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.configuration.InvalidConfigurationException;

final class DuelsRankings {
  interface Connections { Connection open() throws SQLException; }
  private final Connections connections;
  DuelsRankings(Connections connections){this.connections=connections;}
  static String path(String mode,String team,String metric) {
    return "stats.duels."+mode+"."+(team.equals("2v2")?"duplas.":"")+(metric.equals("rating")?"elo":"winstreak");
  }
  static Map<String,List<String>> rank(String mode,Map<String,YamlConfiguration> profiles) {
    Map<String,List<String>> result=new LinkedHashMap<>();
    for(String team:Arrays.asList("1v1","2v2"))for(String metric:Arrays.asList("rating","winstreak")) {
      String path=path(mode,team,metric);
      List<Map.Entry<String,YamlConfiguration>> rows=new ArrayList<>(profiles.entrySet());
      rows.removeIf(row->row.getValue().getLong(path)<=0);
      rows.sort(Comparator.<Map.Entry<String,YamlConfiguration>>comparingLong(row->row.getValue().getLong(path))
          .reversed().thenComparing(Map.Entry::getKey));
      List<String> lines=new ArrayList<>();
      for(Map.Entry<String,YamlConfiguration> row:rows.subList(0,Math.min(100,rows.size())))
        lines.add("§7"+row.getKey()+" §7- §e"+row.getValue().getLong(path));
      result.put(team+"."+metric,lines);
    }
    return result;
  }
  Map<String,List<String>> read(String mode) throws SQLException {
    Map<String,YamlConfiguration> profiles=new LinkedHashMap<>();
    try(Connection db=connections.open();Statement query=db.createStatement();
        ResultSet rows=query.executeQuery("SELECT p.name,d.payload FROM wild_players p JOIN wild_player_data d ON d.player_uuid=p.uuid AND d.namespace='profile' ORDER BY p.name,p.uuid")) {
      while(rows.next()) {
        String name=rows.getString(1);if(name==null)continue;
        YamlConfiguration profile=new YamlConfiguration();
        try {profile.loadFromString(Objects.toString(rows.getString(2),""));}
        catch(InvalidConfigurationException error){throw new SQLException("Perfil inválido no ranking Duels",error);}
        profiles.put(name,profile);
      }
    }
    return rank(mode,profiles);
  }
}
