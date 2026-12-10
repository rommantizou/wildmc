package br.com.wildmc.core.database;

import static org.junit.Assert.*;

import java.sql.*;
import java.util.UUID;
import org.junit.Test;

public class OperatorRepositoryTest {
  private OperatorRepository repository() throws SQLException {
    String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1";
    try (Connection db = DriverManager.getConnection(url);
        Statement sql = db.createStatement()) {
      sql.execute(
          "CREATE TABLE wild_players(uuid VARCHAR(36) PRIMARY KEY,name VARCHAR(16),first_seen"
              + " BIGINT,last_seen BIGINT)");
    }
    OperatorRepository repository = new OperatorRepository(() -> DriverManager.getConnection(url));
    repository.initialize();
    return repository;
  }

  @Test
  public void revokedOperatorIsNotRestoredByAnotherServersOldOpsFile() throws Exception {
    OperatorRepository repository = repository();
    UUID id = UUID.randomUUID();
    repository.importLocal(id, "Administrator");
    assertTrue(repository.enabled(id));
    repository.set(id, "Administrator", false);
    repository.importLocal(id, "Administrator");
    assertFalse(repository.enabled(id));
    assertEquals(Boolean.FALSE, repository.all().get(id));
  }

  @Test
  public void nameLookupsIgnoreCaseButPrivilegesBelongToUuid() throws Exception {
    OperatorRepository repository = repository();
    UUID member = UUID.randomUUID(), admin = UUID.randomUUID();
    repository.remember(admin, "Administrator");
    repository.remember(member, "Member");
    repository.set(admin, "Administrator", true);
    assertEquals(admin, repository.resolve("ADMINISTRATOR"));
    assertFalse(repository.enabled(member));
    assertTrue(repository.enabled(admin));
    assertNull(repository.resolve("Unknown"));
  }

  @Test
  public void grantsAndRevocationsAreVisibleThroughIndependentRepositoryInstances()
      throws Exception {
    OperatorRepository repository = repository();
    UUID id = UUID.randomUUID();
    assertFalse(repository.enabled(id));
    repository.set(id, "Member", true);
    assertTrue(repository.enabled(id));
    repository.set(id, "Member", false);
    assertFalse(repository.enabled(id));
    repository.set(id, "Member", true);
    assertEquals(1, repository.all().size());
  }
}
