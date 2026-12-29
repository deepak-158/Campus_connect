package com.campusconnect.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.socket.*;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WebSocketTests {
    @Value("${local.server.port}") int port; @Autowired Users users; @Autowired Logins logins;

    // sends one message and returns the first reply, or "closed <code>"
    private String firstReply(String message) throws Exception {
        var reply = new CompletableFuture<String>();
        var session = new StandardWebSocketClient().execute(new TextWebSocketHandler() {
            @Override protected void handleTextMessage(WebSocketSession s, TextMessage m) { reply.complete(m.getPayload()); }
            @Override public void afterConnectionClosed(WebSocketSession s, CloseStatus c) { reply.complete("closed " + c.getCode()); }
        }, "ws://localhost:" + port + "/ws").get(5, TimeUnit.SECONDS);
        session.sendMessage(new TextMessage(message));
        String result = reply.get(5, TimeUnit.SECONDS);
        session.close();
        return result;
    }
    @Test void badTokenIsDisconnected() throws Exception {
        assertEquals("closed 1008", firstReply("nonsense"));
    }
    @Test void validTokenIsAccepted() throws Exception {
        User u = new User(); u.name = "T"; u.email = UUID.randomUUID() + "@test.local"; u.role = Role.HOSTELLER; users.save(u);
        String t = UUID.randomUUID().toString();
        Login l = new Login(); l.user = u; l.access = AccountController.hash(t);
        l.accessExpiry = l.refreshExpiry = java.time.Instant.now().plusSeconds(600);
        logins.save(l);
        assertEquals("refresh", firstReply(t));
    }
}
