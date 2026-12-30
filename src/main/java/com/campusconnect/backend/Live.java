package com.campusconnect.backend;

import jakarta.servlet.http.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.web.context.request.*;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.*;

// Sockets carry invalidations, never chat contents.
@Configuration @EnableWebSocket @org.springframework.scheduling.annotation.EnableScheduling
class Live implements WebSocketConfigurer, WebMvcConfigurer, HandlerInterceptor {
    private final Logins logins;
    private final Set<WebSocketSession> open = ConcurrentHashMap.newKeySet();
    @org.springframework.beans.factory.annotation.Value("${app.origin:http://localhost:5173}") String origin;
    private final Messages messages; private final UserBlocks blocks;
    Live(Logins logins, Messages messages, UserBlocks blocks) { this.logins = logins; this.messages = messages; this.blocks = blocks; }

    // "typing:<id>" and "who:<id>", only between people who have chatted and have not blocked each other
    private void signal(WebSocketSession s, String text) throws Exception {
        if (!(s.getAttributes().get("user") instanceof User me) || !text.matches("(typing|who):[0-9]{1,18}")) return;
        Long to = Long.valueOf(text.substring(text.indexOf(':') + 1));
        if (!messages.existsBySenderIdAndRecipientId(me.id, to) && !messages.existsBySenderIdAndRecipientId(to, me.id)) return;
        var peers = open.stream().filter(o -> o.getAttributes().get("user") instanceof User u && u.id.equals(to)).toList();
        if (!peers.isEmpty()) {
            User other = (User) peers.get(0).getAttributes().get("user");
            if (blocks.existsByBlockerAndBlocked(me, other) || blocks.existsByBlockerAndBlocked(other, me)) return;
        }
        if (text.startsWith("who:")) {
            for (var o : open) if (o.getId().equals(s.getId())) o.sendMessage(new TextMessage("online:" + to + ":" + !peers.isEmpty()));
        } else for (var o : peers) o.sendMessage(new TextMessage("typing:" + me.id));
    }

    public void registerWebSocketHandlers(WebSocketHandlerRegistry r) {
        r.addHandler(new TextWebSocketHandler() {
            @Override protected void handleTextMessage(WebSocketSession s, TextMessage token) throws Exception {
                if (token.getPayload().contains(":")) { signal(s, token.getPayload()); return; }
                var login = logins.findByAccess(AccountController.hash(token.getPayload()))
                        .filter(l -> l.accessExpiry.isAfter(java.time.Instant.now()));
                if (login.isEmpty()) { s.close(CloseStatus.POLICY_VIOLATION); return; }
                s.getAttributes().put("user", login.get().user);
                var safe = new ConcurrentWebSocketSessionDecorator(s, 5000, 65536);
                open.removeIf(o -> o.getId().equals(s.getId()));
                open.add(safe);
                safe.sendMessage(new TextMessage("refresh"));
            }
            @Override public void afterConnectionClosed(WebSocketSession s, CloseStatus c) { open.removeIf(o -> o.getId().equals(s.getId())); }
        }, "/ws").setAllowedOrigins(origin);
    }
    @Override public void addInterceptors(InterceptorRegistry r) { r.addInterceptor(this).addPathPatterns("/api/**").excludePathPatterns("/api/auth/**"); }
    static final String CHAT_USERS = Live.class.getName() + ".chatUsers";
    // Collect only the affected accounts, then dispatch after the transaction and
    // response have succeeded. A rollback never produces a notification.
    private static final String CHANGES = Live.class.getName() + ".changes";
    private static class Changes extends HashMap<Long, Set<String>> {}
    static void changed(User user, String... fields) {
        if (user == null || !(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) return;
        var request = attrs.getRequest();
        var changes = (Changes) request.getAttribute(CHANGES);
        if (changes == null) {
            changes = new Changes();
            request.setAttribute(CHANGES, changes);
        }
        Collections.addAll(changes.computeIfAbsent(user.id, key -> new TreeSet<>()), fields);
    }
    static void sale(Sale sale) {
        changed(sale.buyer, "sales");
        changed(sale.item.seller, "sales");
    }
    static void delivery(Errand errand) {
        changed(errand.requester, "errands");
        changed(errand.runner, "errands");
    }
    static void payment(Payment payment) {
        String field = payment.orderKey.startsWith("s") ? "sales" : "errands";
        changed(payment.payer, field, "notes");
        changed(payment.payee, field, "notes");
    }

    @Override public void afterCompletion(HttpServletRequest req, HttpServletResponse res, Object h, Exception e) {
        if (!Set.of("POST", "PUT", "DELETE").contains(req.getMethod()) || res.getStatus() >= 300 || e != null) return;
        String path = req.getRequestURI().substring(req.getContextPath().length());
        boolean moderation = path.startsWith("/api/admin/users/");
        boolean market = moderation || path.matches("/api/(admin/)?items(/.*)?|/api/sales/\\d+/(confirm|decline)");
        boolean board = moderation || path.matches("/api/errands(/\\d+/(accept|cancel))?")
            || (req.getMethod().equals("DELETE") && path.startsWith("/api/errands/"));
        boolean profile = path.matches("/api/me(/avatar|/verify/.*)?");
        var changes = (Changes) req.getAttribute(CHANGES);
        var recipients = req.getAttribute(CHAT_USERS);
        for (var s : open) {
            if (!(s.getAttributes().get("user") instanceof User user)) continue;
            Set<String> fields = new TreeSet<>();
            if (changes != null) fields.addAll(changes.getOrDefault(user.id, Set.of()));
            if (recipients instanceof Set<?> ids && ids.contains(user.id)) fields.add("inbox");
            if (market && user.role == Role.HOSTELLER) fields.add("items");
            if (board && user.role == Role.DAY_SCHOLAR) fields.add("errands");
            if (user.email.equals(req.getRemoteUser())) {
                if (profile) fields.add("me");
                if (path.startsWith("/api/notes/")) fields.add("notes");
                if (path.startsWith("/api/wishlist/")) fields.add("items");
            }
            if (path.equals("/api/runners")) fields.add("runners");
            if (fields.isEmpty()) continue;
            try { s.sendMessage(new TextMessage(String.join(",", fields))); } catch (Exception x) { open.remove(s); }
        }
    }
}
