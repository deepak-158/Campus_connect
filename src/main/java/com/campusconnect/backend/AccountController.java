package com.campusconnect.backend;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.Principal;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api")
class AccountController {
    private final Users users; private final PasswordEncoder encoder; private final ObjectProvider<JavaMailSender> mail;
    @Value("${google.client-id:}") String clientId;
    @Value("${app.log-codes:false}") boolean logCodes;
    @Value("${app.mail-from:}") String from;
    private final JwtDecoder google;
    private final Logins logins;
    @org.springframework.beans.factory.annotation.Autowired private Admins admins;
    @org.springframework.beans.factory.annotation.Autowired private jakarta.servlet.http.HttpServletRequest request;
    AccountController(Users u, PasswordEncoder e, ObjectProvider<JavaMailSender> m, Logins l, JwtDecoder google) {
        users = u; encoder = e; mail = m; logins = l; this.google = google;
    }

    static String hash(String s) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static ResponseStatusException fail(HttpStatus s) { return new ResponseStatusException(s); }
    private static String field(Map<String, String> m, String k, int min) {
        String v = m.getOrDefault(k, "").trim();
        if (v.length() < min || v.length() > 100) throw fail(HttpStatus.BAD_REQUEST);
        return v;
    }
    private static String strong(Map<String, String> m) {
        String p = field(m, "password", 8);
        if (!p.matches(".*[A-Za-z].*") || !p.matches(".*[0-9].*")) throw fail(HttpStatus.BAD_REQUEST);
        return p;
    }
    private Map<String, String> session(User u) {
        if (u.suspended) throw fail(HttpStatus.FORBIDDEN);
        users.save(u);
        logins.deleteAll(logins.findByUser(u).stream().filter(l -> l.refreshExpiry.isBefore(Instant.now())).toList());
        Login l = new Login(); l.user = u;
        String agent = Objects.toString(request.getHeader("User-Agent"), "Unknown device");
        l.device = agent.substring(0, Math.min(agent.length(), 200));
        l.refreshExpiry = Instant.now().plusSeconds(30 * 86400);
        return issue(l);
    }
    private Map<String, String> issue(Login l) {
        String access = UUID.randomUUID().toString(), refresh = UUID.randomUUID().toString();
        l.access = hash(access); l.refresh = hash(refresh); l.accessExpiry = Instant.now().plusSeconds(900);
        logins.save(l);
        return Map.of("token", access, "refresh", refresh);
    }
    @PostMapping("/auth/refresh") Map<String, String> renew(@RequestBody Map<String, String> m) {
        String h = hash(m.getOrDefault("refresh", ""));
        Login l = logins.findByRefresh(h).orElse(null);
        if (l == null) {
            logins.findByPrevious(h).ifPresent(logins::delete); // an old token came back: treat it as stolen
            throw fail(HttpStatus.UNAUTHORIZED);
        }
        if (l.refreshExpiry.isBefore(Instant.now())) throw fail(HttpStatus.UNAUTHORIZED);
        l.previous = h;
        return issue(l);
    }
    @GetMapping("/me/sessions") List<Map<String, Object>> devices(Principal p) {
        return logins.findByUser(me(p)).stream().filter(l -> l.refreshExpiry.isAfter(Instant.now()))
            .map(l -> Map.<String, Object>of("id", l.id, "device", l.device, "created", l.created)).toList();
    }
    @DeleteMapping("/me/sessions/{id}") void revoke(@PathVariable Long id, Principal p) {
        Login l = logins.findById(id).orElseThrow();
        if (!l.user.id.equals(me(p).id)) throw fail(HttpStatus.NOT_FOUND);
        logins.delete(l);
    }
    // by refresh token, so signing out works even after the access token has expired
    @PostMapping("/auth/logout") void signOut(@RequestBody Map<String, String> m) {
        logins.findByRefresh(hash(m.getOrDefault("refresh", ""))).ifPresent(logins::delete);
    }
    @PostMapping("/me/logout") void logout(@RequestHeader("Authorization") String header) {
        logins.findByAccess(hash(header.substring(7))).ifPresent(logins::delete);
    }
    private User find(Map<String, String> m) { return users.findByEmail(field(m, "email", 3).toLowerCase()).orElse(null); }

    @PostMapping("/auth/register") Map<String, String> register(@RequestBody Map<String, String> m) {
        User u = new User();
        u.name = field(m, "name", 1); u.email = field(m, "email", 3).toLowerCase();
        u.password = encoder.encode(strong(m)); u.role = Role.valueOf(field(m, "role", 1));
        users.save(u); send(u, "email");
        return session(u);
    }
    @PostMapping("/auth/login") Map<String, String> login(@RequestBody Map<String, String> m) {
        User u = find(m);
        if (u == null || u.password == null || !encoder.matches(m.getOrDefault("password", ""), u.password)) throw fail(HttpStatus.UNAUTHORIZED);
        return session(u);
    }
    @GetMapping("/auth/config") Map<String, String> config() {
        return Map.of("googleClientId", clientId.trim());
    }
    @org.springframework.transaction.annotation.Transactional
    @PostMapping("/auth/google") Map<String, String> social(@RequestBody Map<String, String> m) {
        if (clientId.isBlank()) throw fail(HttpStatus.SERVICE_UNAVAILABLE);
        String credential = m.get("credential");
        if (credential == null || credential.isBlank()) throw fail(HttpStatus.BAD_REQUEST);
        Jwt j = google.decode(credential);
        String issuer = j.getClaimAsString("iss"), subject = j.getSubject();
        String address = j.getClaimAsString("email");
        if (!("accounts.google.com".equals(issuer) || "https://accounts.google.com".equals(issuer))
                || j.getAudience() == null || !j.getAudience().contains(clientId.trim())
                || j.getExpiresAt() == null || !j.getExpiresAt().isAfter(Instant.now())
                || subject == null || subject.isBlank() || address == null || address.isBlank()
                || !Boolean.TRUE.equals(j.getClaimAsBoolean("email_verified"))) throw fail(HttpStatus.UNAUTHORIZED);
        String email = address.toLowerCase(Locale.ROOT);
        User u = users.findByGoogleSubject(subject).orElse(null);
        if (u != null && !email.equalsIgnoreCase(u.email)) throw fail(HttpStatus.CONFLICT);
        if (u == null) {
            // Link by email only when Google manages the mailbox (Gmail or Workspace).
            if (!email.endsWith("@gmail.com") && !org.springframework.util.StringUtils.hasText(j.getClaimAsString("hd")))
                throw fail(HttpStatus.FORBIDDEN);
            u = users.findByEmail(email).orElse(null);
            if (u != null && u.googleSubject != null) throw fail(HttpStatus.CONFLICT);
        }
        if (u == null) {
            if (!m.containsKey("role")) throw fail(HttpStatus.PRECONDITION_REQUIRED);
            u = new User(); u.email = email; u.role = Role.valueOf(field(m, "role", 1));
            u.name = Objects.toString(j.getClaimAsString("name"), email.split("@")[0]);
        } else if (!u.emailVerified) {
            logins.deleteAll(logins.findByUser(u));
            u.password = null;
            u.purpose = null;
        }
        u.googleSubject = subject;
        u.emailVerified = true;
        return session(u);
    }
    private void send(User u, String purpose) {
        if (u.codeExpiry != null && u.codeExpiry.isAfter(Instant.now().plusSeconds(540))) return; // 1 a minute
        String code = "%06d".formatted(new SecureRandom().nextInt(1_000_000));
        u.code = hash(code); u.purpose = purpose; u.tries = 0; u.codeExpiry = Instant.now().plusSeconds(600);
        users.save(u);
        JavaMailSender sender = mail.getIfAvailable();
        if (sender != null && !purpose.equals("phone")) {
            var msg = new SimpleMailMessage();
            if (!from.isBlank()) msg.setFrom(from);
            msg.setTo(u.email); msg.setSubject("Campus Connect code"); msg.setText("Your code is " + code);
            try { sender.send(msg); } catch (org.springframework.mail.MailException e) { System.err.println("Mail failed: " + e.getMessage()); }
        } else if (logCodes) System.out.println("DEV ONLY code for " + u.email + " (" + purpose + "): " + code);
    }
    private void check(User u, String purpose, String code) {
        if (u == null || !purpose.equals(u.purpose) || u.tries >= 5 || u.codeExpiry.isBefore(Instant.now())) throw fail(HttpStatus.BAD_REQUEST);
        if (!hash(code).equals(u.code)) { u.tries++; users.save(u); throw fail(HttpStatus.BAD_REQUEST); }
        u.purpose = null;
    }
    @PostMapping("/auth/forgot") void forgot(@RequestBody Map<String, String> m) { User u = find(m); if (u != null) send(u, "reset"); }
    @PostMapping("/auth/reset") void reset(@RequestBody Map<String, String> m) {
        String password = strong(m);
        User u = find(m); check(u, "reset", field(m, "code", 6));
        u.password = encoder.encode(password); u.emailVerified = true; users.save(u);
        logins.deleteAll(logins.findByUser(u));
    }
    private User me(Principal p) { return users.findByEmail(p.getName()).orElseThrow(); }
    @GetMapping("/me") Map<String, Object> current(Principal p) {
        User u = me(p);
        return Map.of("id", u.id, "name", u.name, "role", u.role, "email", u.email, "phone", Objects.toString(u.phone, ""),
            "emailVerified", u.emailVerified, "phoneVerified", u.phoneVerified, "admin", admins.is(u));
    }
    @PutMapping("/me") void update(@RequestBody Map<String, String> m, Principal p) {
        User u = me(p); String phone = field(m, "phone", 10);
        u.name = field(m, "name", 1);
        if (!phone.equals(u.phone)) { u.phone = phone; u.phoneVerified = false; if ("phone".equals(u.purpose)) u.purpose = null; }
        users.save(u);
    }
    @PostMapping("/me/code/{type}") void code(@PathVariable String type, Principal p) {
        if (!type.equals("email") && !type.equals("phone")) throw fail(HttpStatus.BAD_REQUEST);
        send(me(p), type);
    }
    @PostMapping("/me/verify/{type}") void verify(@PathVariable String type, @RequestBody Map<String, String> m, Principal p) {
        User u = me(p); check(u, type, field(m, "code", 6));
        if (type.equals("email")) u.emailVerified = true; else if (type.equals("phone")) u.phoneVerified = true;
        users.save(u);
    }
}
