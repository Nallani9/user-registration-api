package com.nallani.login.registration.rest;

import com.nallani.login.registration.model.*;
import com.nallani.login.registration.service.LoginService;
import com.nallani.login.registration.service.impl.JwtServiceImpl;
import com.nallani.login.registration.service.impl.TokenGenerationServiceImpl;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.security.MessageDigest;
import java.util.List;
import java.util.regex.Pattern;

import static java.nio.charset.StandardCharsets.UTF_8;

@RestController
public class RestResource {
    private static final Pattern HEADER = Pattern.compile("^[a-zA-Z0-9()%\\-=*?;,+/:&_ .]*$");
    private final LoginService loginService;
    private final JwtServiceImpl jwtService;
    private final String adminKey;

    public RestResource(LoginService loginService, JwtServiceImpl jwtService,
                        @Value("${registration.admin-key}") String adminKey) {
        this.loginService = loginService;
        this.jwtService = jwtService;
        this.adminKey = adminKey;
    }

    @PostMapping("/registration")
    @ResponseStatus(HttpStatus.CREATED)
    public LoginResult registration(@Valid @RequestBody CreateUserRequest request, HttpServletResponse response) {
        LoginResult result = loginService.register(request);
        response.setHeader("JWT", jwtService.createJWT());
        return result;
    }

    @PostMapping("/login")
    public LoginResult login(@RequestBody Login login, HttpServletRequest request, HttpServletResponse response,
                             @RequestHeader("x-useragent") String agent,
                             @RequestHeader("x-ipaddress") String ip,
                             @RequestHeader("x-application-context") String application,
                             @RequestHeader("x-device-token") String device,
                             @RequestHeader(value = "x-application-view", defaultValue = "") String view) {
        for (String value : List.of(agent, ip, application, device, view)) {
            if (!HEADER.matcher(value).matches()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid client header");
            }
        }
        var token = loginService.login(login);
        if (token.isPresent()) {
            Cookie cookie = new Cookie("transfer-id", token.get());
            cookie.setMaxAge((int) TokenGenerationServiceImpl.TOKEN_LIFETIME.toSeconds());
            cookie.setSecure(true);
            cookie.setHttpOnly(true);
            cookie.setAttribute("SameSite", "Strict");
            cookie.setPath("/");
            response.addCookie(cookie);
            request.getSession();
            response.setHeader("login-session-id", request.changeSessionId());
        }
        return new LoginResult(token.isPresent());
    }

    @GetMapping("/{userName}")
    public LoginResult findUserName(@PathVariable String userName) {
        return loginService.findUserName(userName);
    }

    @PostMapping("/updatePassword")
    public LoginResult updatePassword(@RequestParam(required = false) String transferIdToken,
                                      @RequestHeader(value = "X-Transfer-Id-Token", required = false) String header,
                                      @Valid @RequestBody Login login) {
        if ((header == null) == (transferIdToken == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide exactly one transfer token");
        }
        return loginService.updatePassword(login, header != null ? header : transferIdToken);
    }

    @GetMapping("/otp/{userName}")
    public Otp generateOtp(@PathVariable String userName) {
        return loginService.generateOtp(userName);
    }

    @PostMapping("/validateOtp")
    public LoginResult validateOtp(@RequestBody Otp otp) {
        return loginService.validateOtp(otp);
    }

    @GetMapping("/deleteUser/{info}")
    public void deleteUser(@PathVariable String info,
                           @RequestHeader(value = "X-Admin-Key", required = false) String key) {
        requireAdmin(key);
        loginService.deleteUser(info);
    }

    @GetMapping("/findAll")
    public List<User> findAllUsers(@RequestHeader(value = "X-Admin-Key", required = false) String key) {
        requireAdmin(key);
        return loginService.findAll();
    }

    private void requireAdmin(String supplied) {
        if (adminKey.isBlank() || supplied == null ||
                !MessageDigest.isEqual(adminKey.getBytes(UTF_8), supplied.getBytes(UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    @GetMapping("/health")
    public String healthCheck() {
        return "OK";
    }
}
