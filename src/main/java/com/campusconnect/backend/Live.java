package com.campusconnect.backend;

import jakarta.servlet.http.*;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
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
    @Override public void afterCompletion(HttpServletRequest req, HttpServletResponse res, Object h, Exception e) {
        if (req.getMethod().equals("GET") || res.getStatus() >= 300 || e != null) return;
        String path = req.getRequestURI().substring(req.getContextPath().length());
        boolean chat = path.startsWith("/api/messages/");
        boolean personal = path.matches("/api/(me|notes|blocks|wishlist|reports)(/.*)?");
        Object recipients = req.getAttribute(CHAT_USERS);
        var event = new TextMessage(chat ? "inbox" : "refresh");
        for (var s : open) {
            if (!(s.getAttributes().get("user") instanceof User user)) continue;
            if (chat && (!(recipients instanceof Set<?> ids) || !ids.contains(user.id))) continue;
            if (personal && !user.email.equals(req.getRemoteUser())) continue;
            try { s.sendMessage(event); } catch (Exception x) { open.remove(s); }
        }
    }
}
