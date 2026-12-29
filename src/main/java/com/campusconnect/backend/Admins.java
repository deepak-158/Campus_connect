package com.campusconnect.backend;

import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// Admins come from server config only, and must have proved they own the address.
@Component
class Admins {
    @Value("${app.admin-emails:}") String emails;
    boolean is(User u) { return u.emailVerified && !u.suspended && Arrays.stream(emails.split(",")).anyMatch(e -> e.trim().equalsIgnoreCase(u.email)); }
}
