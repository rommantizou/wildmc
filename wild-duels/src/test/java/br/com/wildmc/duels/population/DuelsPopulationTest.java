package br.com.wildmc.duels.population;

import br.com.wildmc.shared.ui.duels.DuelsPopulation.Repository;
import java.sql.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class DuelsPopulationTest {
  private Repository repository()throws Exception {
    String url="jdbc:h2:mem:population_"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1";
    Repository repository=new Repository(()->DriverManager.getConnection(url));repository.initialize();return repository;
  }
  private Map<String,Integer> counts(int solo,int duo) {
    Map<String,Integer> values=new HashMap<>();values.put("gladiator:1",solo);values.put("gladiator:2",duo);return values;
  }
  @Test public void countsDifferentBackendsWithoutMixingSoloAndDuos()throws Exception {
    Repository repository=repository();repository.publish("duels-01",counts(3,0));repository.publish("duels-02",counts(2,4));
    assertEquals(Integer.valueOf(5),repository.read().get("gladiator:1"));
    assertEquals(Integer.valueOf(4),repository.read().get("gladiator:2"));
    repository.publish("duels-01",Collections.singletonMap("gladiator:1",1));
    assertEquals(Integer.valueOf(3),repository.read().get("gladiator:1"));
    repository.remove("duels-02");assertEquals(Integer.valueOf(1),repository.read().get("gladiator:1"));
    assertNull(repository.read().get("gladiator:2"));
  }
  @Test public void crashedOrStaleBackendIsExcluded()throws Exception {
    String url="jdbc:h2:mem:stale_"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1";
    Repository repository=new Repository(()->DriverManager.getConnection(url));repository.initialize();
    repository.publish("dead",counts(8,2));
    try(Connection db=DriverManager.getConnection(url);PreparedStatement sql=db.prepareStatement("UPDATE wild_duels_population SET updated_at=?")) {
      sql.setTimestamp(1,new Timestamp(System.currentTimeMillis()-60000));sql.executeUpdate();
    }
    assertTrue(repository.read().isEmpty());
  }
  @Test public void invalidSnapshotDoesNotErasePreviousPopulation()throws Exception {
    Repository repository=repository();repository.publish("live",counts(2,0));
    try{repository.publish("live",Collections.singletonMap("gladiator:1",-1));fail("Accepted negative population");}
    catch(IllegalArgumentException expected){}
    assertEquals(Integer.valueOf(2),repository.read().get("gladiator:1"));
  }
}
