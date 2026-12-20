package com.nallani.login.registration.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import org.springframework.data.domain.Persistable;

import java.util.UUID;

@Entity
@Table(name = "usertable")
public class User implements Persistable<String> {

    @Column(nullable = false)
    private UUID userId;

    @Id
    @Column(nullable = false)
    private String username;

    @Column(nullable = false)
    @JsonIgnore
    private String password;

    @Column(nullable = false)
    private String dateOfBirth;

    private FullName fullName;

    private Address address;

    private String email;

    private String phone;

    @Transient
    private boolean newUser = true;

    @Override
    @JsonIgnore
    public String getId() {
        return username;
    }

    @Override
    @JsonIgnore
    public boolean isNew() {
        return newUser;
    }

    @PostLoad
    @PostPersist
    void markPersisted() {
        newUser = false;
    }

    public UUID getUserId() { return userId; }

    public void setUserId(UUID userId) { this.userId = userId; }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getDateOfBirth() { return dateOfBirth; }

    public void setDateOfBirth(String dateOfBirth) { this.dateOfBirth = dateOfBirth; }

    public FullName getFullName() { return fullName; }

    public void setFullName(FullName fullName) { this.fullName = fullName; }

    public Address getAddress() { return address; }

    public void setAddress(Address address) { this.address = address; }

    public String getEmail() { return email; }

    public void setEmail(String email) { this.email = email; }

    public String getPhone() { return phone; }

    public void setPhone(String phone) { this.phone = phone; }

}
