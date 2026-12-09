package br.com.wildmc.login.auth;

import static org.junit.Assert.*;

import org.junit.Test;

public class PasswordsTest {
  @Test
  public void passwordsAreSaltedAndVerified() throws Exception {
    String hash = Passwords.hash("senha-forte-123");
    assertTrue(Passwords.verify("senha-forte-123", hash));
    assertFalse(Passwords.verify("errada", hash));
    assertNotEquals(hash, Passwords.hash("senha-forte-123"));
    assertFalse(Passwords.verify("senha-forte-123", "inválido"));
  }
}
