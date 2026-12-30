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
@IsolatedDatabase
class WebSocketTests {
    @Autowired Items items;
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
    private class Browser implements AutoCloseable {
        final BlockingQueue<String> updates = new LinkedBlockingQueue<>();
        final User user = new User();
        final String key = UUID.randomUUID().toString();
        final WebSocketSession socket;
        Browser() throws Exception {
            user.name = "Test"; user.email = UUID.randomUUID() + "@test.local"; user.role = Role.HOSTELLER;
            user.emailVerified = true;
            users.save(user);
            Login l = new Login(); l.user = user; l.access = AccountController.hash(key);
            l.accessExpiry = l.refreshExpiry = java.time.Instant.now().plusSeconds(600);
            logins.save(l);
            socket = new StandardWebSocketClient().execute(new TextWebSocketHandler() {
                @Override protected void handleTextMessage(WebSocketSession s, TextMessage m) { updates.add(m.getPayload()); }
            }, "ws://localhost:" + port + "/ws").get(5, TimeUnit.SECONDS);
            socket.sendMessage(new TextMessage(key));
            assertEquals("refresh", updates.poll(5, TimeUnit.SECONDS));
        }
        public void close() throws Exception { socket.close(); }
    }
    @Test void chatOnlyUpdatesParticipatingBrowsers() throws Exception {
        try (Browser buyer = new Browser(); Browser seller = new Browser(); Browser unrelated = new Browser()) {
            Item item = new Item(); item.title = "Book"; item.seller = seller.user; item.price = java.math.BigDecimal.TEN;
            items.save(item);
            var request = java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://localhost:" + port + "/api/messages/" + seller.user.id))
                .header("Authorization", "Bearer " + buyer.key).header("Content-Type", "application/json")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString("{\"text\":\"Is the book available?\"}")).build();
            try (var client = java.net.http.HttpClient.newHttpClient()) {
                assertEquals(200, client.send(request, java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode());
            }
            assertEquals("inbox", buyer.updates.poll(5, TimeUnit.SECONDS));
            assertEquals("inbox", seller.updates.poll(5, TimeUnit.SECONDS));
            org.junit.jupiter.api.Assertions.assertNull(unrelated.updates.poll(300, TimeUnit.MILLISECONDS));
        }
    }
    @Test void validTokenIsAccepted() throws Exception {
        User u = new User(); u.name = "T"; u.email = UUID.randomUUID() + "@test.local"; u.role = Role.HOSTELLER; users.save(u);
        String t = UUID.randomUUID().toString();
        Login l = new Login(); l.user = u; l.access = AccountController.hash(t);
        l.accessExpiry = l.refreshExpiry = java.time.Instant.now().plusSeconds(600);
        logins.save(l);
        assertEquals("refresh", firstReply(t));
    }
    @Test void saleChangesOnlyInvalidateTheRelevantViews() throws Exception {
        try (Browser buyer = new Browser(); Browser seller = new Browser(); Browser observer = new Browser();
             var client = java.net.http.HttpClient.newHttpClient()) {
            Item item = new Item(); item.title = "Book"; item.seller = seller.user; item.price = java.math.BigDecimal.TEN;
            items.save(item);
            var base = "http://localhost:" + port + "/api/";
            var buy = java.net.http.HttpRequest.newBuilder(java.net.URI.create(base + "items/" + item.id + "/buy"))
                .header("Authorization", "Bearer " + buyer.key).POST(java.net.http.HttpRequest.BodyPublishers.noBody()).build();
            assertEquals(200, client.send(buy, java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode());
            assertEquals("items,sales", buyer.updates.poll(5, TimeUnit.SECONDS));
            assertEquals("items,notes,sales", seller.updates.poll(5, TimeUnit.SECONDS));
            assertEquals("items", observer.updates.poll(5, TimeUnit.SECONDS));
            var read = java.net.http.HttpRequest.newBuilder(java.net.URI.create(base + "notes/seen"))
                .header("Authorization", "Bearer " + seller.key).POST(java.net.http.HttpRequest.BodyPublishers.noBody()).build();
            assertEquals(200, client.send(read, java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode());
            assertEquals("notes", seller.updates.poll(5, TimeUnit.SECONDS));
            org.junit.jupiter.api.Assertions.assertNull(observer.updates.poll(250, TimeUnit.MILLISECONDS));
            org.junit.jupiter.api.Assertions.assertNull(buyer.updates.poll(250, TimeUnit.MILLISECONDS));
        }
    }
}
