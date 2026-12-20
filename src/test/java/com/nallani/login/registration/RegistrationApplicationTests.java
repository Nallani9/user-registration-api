package com.nallani.login.registration;

import com.nallani.login.registration.model.Login;
import com.nallani.login.registration.repository.UserRepository;
import com.nallani.login.registration.service.impl.LoginServiceImpl;
import com.nallani.login.registration.service.impl.MyEmailServiceImpl;
import com.nallani.login.registration.service.impl.OtpServiceImpl;
import com.nallani.login.registration.service.impl.TokenGenerationServiceImpl;
import com.nallani.login.registration.service.impl.JwtServiceImpl;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.Base64;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "server.ssl.enabled=false",
        "REGISTRATION_KEYSTORE_PASSWORD=test-only",
        "spring.datasource.url=jdbc:h2:mem:registration;MODE=PostgreSQL",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.sql.init.schema-locations=classpath:schema.sql",
        "spring.mail.host=localhost",
        "spring.mail.username=sender@example.invalid",
        "spring.mail.password=",
        "registration.admin-key=test-admin"
})
@AutoConfigureMockMvc
class RegistrationApplicationTests {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired JwtServiceImpl jwt;
    @Autowired TransactionTemplate transactions;
    @Autowired OtpServiceImpl codes;
    @Autowired MyEmailServiceImpl email;
    @MockitoBean JavaMailSender mail;

    @DynamicPropertySource
    static void signingKey(DynamicPropertyRegistry registry) {
        String key = Base64.getEncoder().encodeToString(Jwts.SIG.HS256.key().build().getEncoded());
        registry.add("registration.jwt-secret", () -> key);
    }

    private MockHttpServletRequestBuilder register(String username) {
        return post("/registration").contentType(MediaType.APPLICATION_JSON).content("""
                {"username":"%s","password":"firstPass","dateOfBirth":"01/02/1990",
                 "fullName":{"firstName":"Example"},"address":{"postalCode":"10001"},
                 "email":"account@example.invalid","phone":"5551230000"}
                """.formatted(username));
    }

    private ResultActions login(String username, String password) throws Exception {
        return mvc.perform(post("/login").header("x-useragent", "test").header("x-ipaddress", "127.0.0.1")
                .header("x-application-context", "demo").header("x-device-token", "local")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"%s","password":"%s"}
                        """.formatted(username, password)));
    }

    @Test
    void healthAndApiDocsAreAvailable() throws Exception {
        mvc.perform(get("/health")).andExpect(status().isOk()).andExpect(content().string("OK"));
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/registration'].post").exists());
    }

    @Test
    void registrationIsInsertOnlyAndTransferRequiresSuccessfulLogin() throws Exception {
        var response = mvc.perform(register("abc123")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.resultType").value(true)).andReturn().getResponse();
        assertThat(jwt.decodeJWT(response.getHeader("JWT")).getId()).isNotBlank();
        var original = users.findByUsername("abc123");
        assertThat(original.getPassword()).startsWith("{pbkdf2").hasSizeLessThanOrEqualTo(255);
        mvc.perform(register("abc123")).andExpect(status().isConflict()).andExpect(header().doesNotExist("JWT"));
        assertThat(users.findByUsername("abc123").getUserId()).isEqualTo(original.getUserId());

        var token = login("abc123", "firstPass").andExpect(jsonPath("$.resultType").value(true))
                .andExpect(cookie().secure("transfer-id", true)).andExpect(cookie().httpOnly("transfer-id", true))
                .andExpect(header().exists("login-session-id")).andReturn().getResponse().getCookie("transfer-id");
        login("abc123", "invalid").andExpect(jsonPath("$.resultType").value(false))
                .andExpect(cookie().doesNotExist("transfer-id")).andExpect(header().doesNotExist("login-session-id"));
        var update = post("/updatePassword").param("transferIdToken", token.getValue())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"username":"abc123","password":"secondPass"}
                        """);
        mvc.perform(update).andExpect(status().isOk());
        mvc.perform(update).andExpect(status().isForbidden());
        login("abc123", "secondPass").andExpect(jsonPath("$.resultType").value(true));
    }

    @Test
    void passwordChangeRejectsStaleGrantsAndRequiresAnExplicitToken() throws Exception {
        mvc.perform(register("hdr123")).andExpect(status().isCreated());
        var cookie = login("hdr123", "firstPass").andReturn().getResponse().getCookie("transfer-id");
        var user = users.findByUsername("hdr123");
        user.setPassword("changedByAnotherInstance");
        users.saveAndFlush(user);

        String body = """
                {"username":"hdr123","password":"nextPass"}
                """;
        mvc.perform(post("/updatePassword").param("transferIdToken", cookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        var fresh = login("hdr123", "changedByAnotherInstance").andReturn().getResponse().getCookie("transfer-id");
        mvc.perform(post("/updatePassword").cookie(fresh).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/updatePassword").header("X-Transfer-Id-Token", fresh.getValue())
                        .param("transferIdToken", "conflicting").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/updatePassword").header("X-Transfer-Id-Token", fresh.getValue())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        login("hdr123", "nextPass").andExpect(jsonPath("$.resultType").value(true));
    }

    @Test
    void onlyOneServerCanUpdateTheSamePasswordVersion() throws Exception {
        mvc.perform(register("race123")).andExpect(status().isCreated());
        // Independent nodes have separate token caches and share just the database.
        var first = new LoginServiceImpl(users, codes, email, new TokenGenerationServiceImpl());
        var second = new LoginServiceImpl(users, codes, email, new TokenGenerationServiceImpl());
        Login original = new Login();
        original.setUsername("race123");
        original.setPassword("firstPass");
        String firstToken = first.login(original).orElseThrow();
        String secondToken = second.login(original).orElseThrow();
        var ready = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var one = executor.submit(() -> attemptChange(first, firstToken, "onePass", ready));
            var two = executor.submit(() -> attemptChange(second, secondToken, "twoPass", ready));
            boolean firstWon = one.get(15, TimeUnit.SECONDS);
            assertThat(two.get(15, TimeUnit.SECONDS)).isNotEqualTo(firstWon);
            login("race123", firstWon ? "onePass" : "twoPass").andExpect(jsonPath("$.resultType").value(true));
        }
    }

    private boolean attemptChange(LoginServiceImpl server, String token, String password, CyclicBarrier ready) {
        try {
            return transactions.execute(status -> {
                // Force both persistence contexts to load the same prior version before either update.
                users.findByUsername("race123");
                try {
                    ready.await(5, TimeUnit.SECONDS);
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
                Login change = new Login();
                change.setUsername("race123");
                change.setPassword(password);
                return server.updatePassword(change, token).resultType();
            });
        } catch (ResponseStatusException ex) {
            assertThat(ex.getStatusCode().value()).isEqualTo(403);
            return false;
        }
    }

    @Test
    void legacyLoginDoesNotModifyExistingRecords() throws Exception {
        mvc.perform(register("old123")).andExpect(status().isCreated());
        var legacy = users.findByUsername("old123");
        legacy.setPassword("oldPass");
        users.saveAndFlush(legacy);
        login("old123", "oldPass").andExpect(jsonPath("$.resultType").value(true));
        assertThat(users.findByUsername("old123").getPassword()).isEqualTo("oldPass");
    }

    @Test
    void listingAndDeletionRequireAdminKeyAndNeverExposePassword() throws Exception {
        mvc.perform(register("adm123")).andExpect(status().isCreated());
        mvc.perform(get("/findAll")).andExpect(status().isForbidden());
        mvc.perform(get("/deleteUser/adm123").header("X-Admin-Key", "incorrect")).andExpect(status().isForbidden());
        mvc.perform(get("/findAll").header("X-Admin-Key", "test-admin")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].password").doesNotExist());
        mvc.perform(get("/deleteUser/adm123").header("X-Admin-Key", "test-admin")).andExpect(status().isOk());
        assertThat(users.existsById("adm123")).isFalse();
    }

    @Test
    void otpIsDeliveredByMailOnlyAndCanBeUsedOnce() throws Exception {
        mvc.perform(register("otp123")).andExpect(status().isCreated());
        mvc.perform(get("/otp/otp123")).andExpect(status().isOk()).andExpect(jsonPath("$.code").doesNotExist());
        var verify = otpRequest("otp123");
        mvc.perform(verify).andExpect(jsonPath("$.resultType").value(true));
        mvc.perform(verify).andExpect(jsonPath("$.resultType").value(false));
    }

    @Test
    void mailFailureInvalidatesTheUnsentCode() throws Exception {
        mvc.perform(register("err123")).andExpect(status().isCreated());
        doThrow(new MailSendException("offline")).when(mail).send(any(SimpleMailMessage.class));
        mvc.perform(get("/otp/err123")).andExpect(status().isServiceUnavailable());
        mvc.perform(otpRequest("err123")).andExpect(jsonPath("$.resultType").value(false));
    }

    private MockHttpServletRequestBuilder otpRequest(String username) {
        var sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(sent.capture());
        assertThat(sent.getValue().getTo()).containsExactly("account@example.invalid");
        var matcher = Pattern.compile("[0-9]{6}").matcher(sent.getValue().getText());
        assertThat(matcher.find()).isTrue();
        return post("/validateOtp").contentType(MediaType.APPLICATION_JSON).content("""
                {"username":"%s","code":"%s"}
                """.formatted(username, matcher.group()));
    }
}
