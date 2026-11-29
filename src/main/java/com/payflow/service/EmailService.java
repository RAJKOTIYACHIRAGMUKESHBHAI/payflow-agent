package com.payflow.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {
    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private final ObjectProvider<JavaMailSender> mailSender;
    @Value("${mail.from:payflowagent.app@gmail.com}") private String from;

    public EmailService(ObjectProvider<JavaMailSender> mailSender){ this.mailSender=mailSender; }

    public void send(String to, String subject, String text){
        JavaMailSender sender=mailSender.getIfAvailable();
        if(sender==null) {
            log.warn("Email service not configured. Simulated email to {} | Subject: {} | Body: {}", to, subject, text);
            return;
        }
        try {
            SimpleMailMessage message=new SimpleMailMessage();
            message.setFrom(from); message.setTo(to); message.setSubject(subject); message.setText(text);
            sender.send(message);
        } catch (Exception e) {
            log.error("Failed to send email to {}: {}. Fallback log -> Subject: {} | Body: {}", to, e.getMessage(), subject, text);
        }
    }
}