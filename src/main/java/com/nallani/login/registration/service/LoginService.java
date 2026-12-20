package com.nallani.login.registration.service;

import com.nallani.login.registration.model.*;

import java.util.List;
import java.util.Optional;

public interface LoginService {
    LoginResult register(CreateUserRequest userRequest);

    LoginResult findUserName(String username);

    LoginResult updatePassword(Login loginData, String transferIdToken);

    Optional<String> login(Login loginData);

    Otp generateOtp(String userName);

    LoginResult validateOtp(Otp otp);

    void deleteUser(String info);

    List<User> findAll();
}
