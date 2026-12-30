package com.campusconnect.backend;

import java.lang.annotation.*;
import org.springframework.test.context.TestPropertySource;

// Ignore the application's DB_URL even when running a single test in an IDE.
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:mysql://127.0.0.1:${TEST_DB_PORT:3306}/campus_connect_test?createDatabaseIfNotExist=true",
    "spring.datasource.username=${TEST_DB_USER:${DB_USER:root}}",
    "spring.datasource.password=${TEST_DB_PASSWORD:${DB_PASSWORD:}}",
    "spring.jpa.hibernate.ddl-auto=update",
    "spring.autoconfigure.exclude=org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration",
    "app.log-codes=false",
    "app.admin-emails=",
    "google.client-id="
})
@interface IsolatedDatabase {}
