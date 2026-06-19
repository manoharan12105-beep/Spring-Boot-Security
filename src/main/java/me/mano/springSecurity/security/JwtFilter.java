package me.mano.springSecurity.security;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class JwtFilter extends OncePerRequestFilter{


  @Autowired
  private MyUserDetailsService userDetailsService;

  private final JwtService jwtService;

  JwtFilter(JwtService jwtService) {
    this.jwtService = jwtService;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
        String authHeader = request.getHeader("Authorization");

        if(authHeader == null || !authHeader.startsWith("Bearer ")) {
          filterChain.doFilter(request, response);
          return;
        }

        String token = authHeader.substring(7);

        if(!jwtService.validateToken(token)) {
          filterChain.doFilter(request, response);
          return; 
        }

        String username = jwtService.extractUsername(token);

        if(SecurityContextHolder.getContext().getAuthentication() == null) {
          UserDetails userDetails =  userDetailsService.loadUserByUsername(username);
          
          UsernamePasswordAuthenticationToken authToken =
            new UsernamePasswordAuthenticationToken(
                    userDetails,                      // Authenticated User
                    null,                             // Password not required anymore
                    userDetails.getAuthorities()      // Roles / Permissions
          );

          // SecurityContextHolder -> Current Logged-In User Box
          SecurityContextHolder.getContext().setAuthentication(authToken);
        }


        filterChain.doFilter(request, response);
      }
}


/**
 * 1. Read Authorization Header
 * 2. Check Bearer Token
 * 3. Extract JWT
 * 4. Validate JWT
 * 5. Extract Username
 * 6. Load UserDetails
 * 7. Create Authentication Object
 * 8. Put Into SecurityContextHolder
 * 9. Continue Request
 */
