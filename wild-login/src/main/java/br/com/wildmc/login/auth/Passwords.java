package br.com.wildmc.login.auth;

import java.security.*;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class Passwords {
  private Passwords() {}

  public static String hash(String password) throws GeneralSecurityException {
    byte[] salt = new byte[16];
    new SecureRandom().nextBytes(salt);
    return "210000:"
        + Base64.getEncoder().encodeToString(salt)
        + ":"
        + Base64.getEncoder().encodeToString(derive(password, salt, 210000));
  }

  public static boolean verify(String password, String stored) throws GeneralSecurityException {
    try {
      String[] parts = stored.split(":");
      int rounds = Integer.parseInt(parts[0]);
      if (parts.length != 3 || rounds < 100000 || rounds > 1000000) return false;
      return MessageDigest.isEqual(
          Base64.getDecoder().decode(parts[2]),
          derive(password, Base64.getDecoder().decode(parts[1]), rounds));
    } catch (IllegalArgumentException | IndexOutOfBoundsException ex) {
      return false;
    }
  }

  private static byte[] derive(String password, byte[] salt, int rounds)
      throws GeneralSecurityException {
    PBEKeySpec key = new PBEKeySpec(password.toCharArray(), salt, rounds, 256);
    try {
      return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(key).getEncoded();
    } finally {
      key.clearPassword();
    }
  }
}
