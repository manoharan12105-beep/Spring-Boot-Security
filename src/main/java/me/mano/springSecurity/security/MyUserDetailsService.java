package me.mano.springSecurity.security;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import me.mano.springSecurity.entity.Users;
import me.mano.springSecurity.repo.UserRepo;


/**
 * This gets the data/entity from the Database and pass it to the UserDetails implement.
 */
@Service
public class MyUserDetailsService implements UserDetailsService {
  
  @Autowired
  private UserRepo userRepo;

  public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
    Users user = userRepo.findByUsername(username);

    if(user == null) {
      throw new UsernameNotFoundException("User not found");
    }

    return new UserPrincipal(user);
  }
}
