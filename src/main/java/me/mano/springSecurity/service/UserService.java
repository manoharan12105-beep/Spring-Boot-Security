package me.mano.springSecurity.service;

import me.mano.springSecurity.security.JwtService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigureOrder;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import me.mano.springSecurity.dto.LoginRequestDto;
import me.mano.springSecurity.entity.Users;
import me.mano.springSecurity.repo.UserRepo;

@Service
public class UserService {
  
  private final JwtService jwtService;

  @Autowired
  private UserRepo userRepo;

  @Autowired
  private PasswordEncoder passwordEncoder;

  @Autowired
  private AuthenticationManager authenticationManager;


  UserService(JwtService jwtService) {
    this.jwtService = jwtService;
  }

  public Users register(Users user) {
    user.setPassword(passwordEncoder.encode(user.getPassword()));
    return userRepo.save(user);
  }


  public String verify(LoginRequestDto loginRequest) {
    Authentication authentication = authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(loginRequest.getUsername(), loginRequest.getPassword()));

    if(authentication.isAuthenticated()) {
      return jwtService.generateToken(loginRequest.getUsername());
    }

    return "Not Authenticated";
  }

}
