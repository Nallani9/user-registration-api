package com.nallani.login.registration.repository;

import com.nallani.login.registration.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, String> {

    User findByUsername(String username);

    @Modifying(clearAutomatically = true)
    @Query("""
            update User u set u.password = :replacement
             where u.username = :username and u.userId = :id and u.password = :currentPassword
            """)
    int replacePassword(String username, UUID id, String currentPassword, String replacement);

    void deleteUserByUsername(String info);

    void deleteUserByDateOfBirth(String info);

    void deleteUserByUserId(UUID info);

    void deleteUserByPhone(String info);

    void deleteUserByEmail(String info);
}
