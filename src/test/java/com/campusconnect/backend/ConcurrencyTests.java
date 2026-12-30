package com.campusconnect.backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest @AutoConfigureMockMvc
@IsolatedDatabase
class ConcurrencyTests {
    @Autowired MockMvc mvc; @Autowired Users users; @Autowired Items items; @Autowired Errands errands;

    private String verified(String email, Role role) throws Exception {
        String body = mvc.perform(post("/api/auth/register").contentType("application/json")
            .content("{\"name\":\"T\",\"email\":\"%s\",\"password\":\"password123\",\"role\":\"%s\"}".formatted(email, role)))
            .andReturn().getResponse().getContentAsString();
        User u = users.findByEmail(email).orElseThrow(); u.emailVerified = true; users.save(u);
        return "Bearer " + body.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }
    private static String email() { return UUID.randomUUID() + "@test.local"; }

    private List<Integer> together(String path, String... tokens) throws Exception {
        var pool = Executors.newFixedThreadPool(tokens.length);
        var start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (String t : tokens) results.add(pool.submit(() -> {
            start.await();
            return mvc.perform(post(path).header("Authorization", t)).andReturn().getResponse().getStatus();
        }));
        start.countDown();
        List<Integer> codes = new ArrayList<>();
        for (var r : results) codes.add(r.get(20, TimeUnit.SECONDS));
        pool.shutdown();
        Collections.sort(codes);
        return codes;
    }

    @Test void onlyOneBuyerCanReserve() throws Exception {
        String sellerEmail = email();
        verified(sellerEmail, Role.HOSTELLER);
        Item i = new Item(); i.title = "Book"; i.price = java.math.BigDecimal.TEN; i.seller = users.findByEmail(sellerEmail).orElseThrow();
        i = items.save(i);
        var codes = together("/api/items/" + i.id + "/buy", verified(email(), Role.HOSTELLER), verified(email(), Role.HOSTELLER));
        Assertions.assertEquals(List.of(200, 409), codes);
    }
    @Test void onlyOneRunnerCanAccept() throws Exception {
        String requester = email();
        verified(requester, Role.HOSTELLER);
        Errand e = new Errand(); e.details = "Milk"; e.dropPoint = "Block 1"; e.reward = java.math.BigDecimal.TEN; e.requester = users.findByEmail(requester).orElseThrow();
        e = errands.save(e);
        var codes = together("/api/errands/" + e.id + "/accept", verified(email(), Role.DAY_SCHOLAR), verified(email(), Role.DAY_SCHOLAR));
        Assertions.assertEquals(List.of(200, 409), codes);
    }
}
