package me.mano.springSecurity.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import me.mano.springSecurity.entity.Users;
import java.util.List;


@Repository
public interface UserRepo extends JpaRepository<Users, Long>{
  Users findByUsername(String username);
}
