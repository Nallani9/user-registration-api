package com.nallani.login.registration.service.impl;

import com.nallani.login.registration.model.*;
import com.nallani.login.registration.repository.UserRepository;
import com.nallani.login.registration.service.LoginService;
import com.nallani.login.registration.util.RegExConstants;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.MessageDigest;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static java.nio.charset.StandardCharsets.UTF_8;

@Service
public class LoginServiceImpl implements LoginService {
    private static final String PASSWORD_PREFIX = "{pbkdf2@SpringSecurity_v5_8}";
    private final Pbkdf2PasswordEncoder passwords = Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    private final UserRepository users;
    private final OtpServiceImpl codes;
    private final MyEmailServiceImpl mail;
    private final TokenGenerationServiceImpl transfers;

    public LoginServiceImpl(UserRepository users, OtpServiceImpl codes, MyEmailServiceImpl mail,
                            TokenGenerationServiceImpl transfers) {
        this.users = users;
        this.codes = codes;
        this.mail = mail;
        this.transfers = transfers;
    }

    @Override
    public LoginResult register(CreateUserRequest request) {
        User user = new User();
        user.setUserId(UUID.randomUUID());
        user.setUsername(request.getUsername());
        user.setPassword(PASSWORD_PREFIX + passwords.encode(request.getPassword()));
        user.setDateOfBirth(request.getDateOfBirth());
        user.setFullName(request.getFullName());
        user.setAddress(request.getAddress());
        user.setEmail(request.getEmail());
        user.setPhone(request.getPhone());

        // Assigned usernames must be inserted, never merged over an existing account.
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            if (ex.getMostSpecificCause() instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Account already exists");
            }
            throw ex;
        }
        return new LoginResult(true);
    }

    @Override
    public LoginResult findUserName(String username) {
        return new LoginResult(users.existsById(username));
    }

    @Override
    @Transactional
    public LoginResult updatePassword(Login login, String token) {
        User user = users.findByUsername(login.getUsername());
        if (user == null || !transfers.consume(user, token)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        // Another server may have consumed its own grant since we read the user.
        String replacement = PASSWORD_PREFIX + passwords.encode(login.getPassword());
        if (users.replacePassword(user.getUsername(), user.getUserId(), user.getPassword(), replacement) != 1) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return new LoginResult(true);
    }

    @Override
    public Optional<String> login(Login login) {
        if (login.getUsername() == null || login.getPassword() == null) {
            return Optional.empty();
        }
        User user = users.findByUsername(login.getUsername());
        if (user == null || !matches(login.getPassword(), user.getPassword())) {
            return Optional.empty();
        }
        return Optional.of(transfers.generateTransferIdToken(user));
    }

    private boolean matches(String supplied, String stored) {
        if (stored.startsWith(PASSWORD_PREFIX)) {
            return passwords.matches(supplied, stored.substring(PASSWORD_PREFIX.length()));
        }
        // Preserve existing pre-upgrade accounts until the owner changes their password.
        return MessageDigest.isEqual(supplied.getBytes(UTF_8), stored.getBytes(UTF_8));
    }

    @Override
    public Otp generateOtp(String username) {
        User user = users.findByUsername(username);
        if (user != null) {
            String id = user.getUserId().toString();
            String code = codes.generateOTP(id);
            try {
                mail.sendOtp(user.getEmail(), code);
            } catch (MailException ex) {
                codes.consume(id, code);
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Unable to send verification code", ex);
            }
        }
        return new Otp(username, null);
    }

    @Override
    public LoginResult validateOtp(Otp otp) {
        User user = otp.username() == null ? null : users.findByUsername(otp.username());
        return new LoginResult(user != null && codes.consume(user.getUserId().toString(), otp.code()));
    }

    @Override
    @Transactional
    public void deleteUser(String info) {
        if (info.matches(RegExConstants.USER_NAME_THREE)) {
            users.deleteUserByUsername(info);
        } else if (info.matches(RegExConstants.DATE_OF_BIRTH)) {
            users.deleteUserByDateOfBirth(info);
        } else if (info.matches(RegExConstants.UUID)) {
            users.deleteUserByUserId(UUID.fromString(info));
        } else if (info.matches(RegExConstants.EMAIL)) {
            users.deleteUserByEmail(info);
        } else if (info.matches(RegExConstants.PHONE)) {
            users.deleteUserByPhone(info);
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported account identifier");
        }
    }

    @Override
    public List<User> findAll() {
        return users.findAll();
    }
}
