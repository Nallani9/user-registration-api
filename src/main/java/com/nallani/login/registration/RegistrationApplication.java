package com.nallani.login.registration;

import org.apache.catalina.connector.Connector;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class RegistrationApplication {
    public static void main(String[] args) {
        SpringApplication.run(RegistrationApplication.class, args);
    }

    @Bean
    @ConditionalOnProperty("http.port")
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> httpConnector(@Value("${http.port}") int port) {
        return factory -> {
            Connector connector = new Connector();
            connector.setPort(port);
            factory.addAdditionalTomcatConnectors(connector);
        };
    }
}
