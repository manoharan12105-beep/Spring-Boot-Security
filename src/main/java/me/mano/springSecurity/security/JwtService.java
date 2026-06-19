package me.mano.springSecurity.security;

import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.stereotype.Service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@Service
public class JwtService  {
  private final String SECRET = "mySuperSecretKeyMySuperSecretKeyMySuperSecretKey";

  /**
   * Gets Signing Key
   * @return
   */
  public SecretKey getSigningKey() {
    return Keys.hmacShaKeyFor(SECRET.getBytes());
  }

  /**
   * Generates JWT (token Generating method)
   * @param username
   * @return
   */
  public String generateToken(String username) {
    return Jwts.builder()
            .subject(username)
            .issuedAt(new Date())
            .expiration(new Date(
              System.currentTimeMillis() + 1000 * 60 * 60
            ))
            .signWith(getSigningKey())
            .compact();
  }

  /**
   * Gets Username(subject) from the JWT (Token)
   * @param token
   * @return
   */
  public String extractUsername( String token) {
    return Jwts.parser()
              .verifyWith(getSigningKey())
              .build()
              .parseSignedClaims(token)
              .getPayload()
              .getSubject();
  }

  /**
   * Validates the JWT(token)
   * 
   * Checks : 
   *      Signature validity
   *      Token Expired?
   *      Token Corrupted?
   * 
   * if all checks are ok? then return true, else false
   * @param token
   * @return
   */
  public boolean validateToken (String token) {
    try {
      Jwts.parser()
          .verifyWith(getSigningKey())
          .build()
          .parseSignedClaims(token);

      return true;
    } catch (Exception e){
      return false;
    }
  }

}
