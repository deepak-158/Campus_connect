package com.campusconnect.backend;

import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// Admins come from server config only, and must have proved they own the address.
@Component
class Admins {
    @Value("${app.admin-emails:}") String emails;
    java.util.List<String> addresses() {
        return Arrays.stream(emails.split(",", -1)).map(e -> e.trim().toLowerCase(java.util.Locale.ROOT)).toList();
    }
    boolean is(User u) { return u.emailVerified && !u.suspended && addresses().contains(u.email.toLowerCase(java.util.Locale.ROOT)); }
}
