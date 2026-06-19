package me.mano.springSecurity.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import me.mano.springSecurity.dto.LoginRequestDto;
import me.mano.springSecurity.entity.Users;
import me.mano.springSecurity.service.UserService;

@RestController
@RequestMapping("/auth")
public class authController {
  
  @Autowired
  private UserService userService;

  @PostMapping("/register")
  public Users register(@RequestBody Users user) {
      return userService.register(user);
  }

  @PostMapping("/login")
  public String login(@RequestBody LoginRequestDto loginRequest) {
    return userService.verify(loginRequest);
  }
}
