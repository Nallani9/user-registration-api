package com.nallani.login.registration.service.impl;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class MyEmailServiceImpl {
    private final JavaMailSender sender;
    private final String from;

    public MyEmailServiceImpl(JavaMailSender sender, @Value("${spring.mail.username}") String from) {
        this.sender = sender;
        this.from = from;
    }

    public void sendOtp(String to, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject("Your account verification code");
        message.setText("Your verification code is " + code + ". It expires in 15 minutes.");
        sender.send(message);
    }
}
