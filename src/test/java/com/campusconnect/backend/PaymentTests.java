package com.campusconnect.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest @AutoConfigureMockMvc
@IsolatedDatabase
class PaymentTests {
    @Autowired Notes notes; @Autowired Errands errands; @Autowired SalesController controller;
    @Autowired MockMvc mvc; @Autowired Users users; @Autowired Items items; @Autowired Sales sales; @Autowired Payments payments; @Autowired Logins logins;

    private User user() {
        User u = new User(); u.name = "T"; u.email = UUID.randomUUID() + "@test.local"; u.role = Role.HOSTELLER; u.emailVerified = true;
        return users.save(u);
    }
    private String token(User u) {
        String t = UUID.randomUUID().toString();
        Login l = new Login(); l.user = u; l.access = AccountController.hash(t);
        l.accessExpiry = l.refreshExpiry = java.time.Instant.now().plusSeconds(600);
        logins.save(l);
        return "Bearer " + t;
    }
    private int call(String path, String token, String body) throws Exception {
        return mvc.perform(post(path).header("Authorization", token).contentType("application/json").content(body))
            .andReturn().getResponse().getStatus();
    }
    @Test void paymentMovesFromPendingToVerified() throws Exception {
        User seller = user(), buyer = user();
        Item i = new Item(); i.title = "Lamp"; i.price = java.math.BigDecimal.TEN; i.seller = seller; i = items.save(i);
        String s = token(seller), b = token(buyer);
        assertEquals(200, call("/api/items/" + i.id + "/buy", b, ""));
        Long sale = sales.findByItem(i).get(0).id;
        assertEquals(200, call("/api/sales/" + sale + "/confirm", s, ""));
        assertEquals(1, payments.findByOrderKeyAndStatus("s" + sale, PaymentStatus.PENDING).size());
        String ref = "{\"ref\":\"" + UUID.randomUUID().toString().replace("-", "") + "\"}";
        assertEquals(403, call("/api/sales/" + sale + "/paid", s, ref)); // only the buyer pays
        assertEquals(200, call("/api/sales/" + sale + "/paid", b, ref));
        assertEquals(1, payments.findByOrderKeyAndStatus("s" + sale, PaymentStatus.SUBMITTED).size());
        assertEquals(200, call("/api/sales/" + sale + "/received", s, ""));
        assertEquals(1, payments.findByOrderKeyAndStatus("s" + sale, PaymentStatus.VERIFIED).size());
        int alerts = notes.findByUserOrderByIdDesc(buyer).size();
        assertEquals(200, call("/api/sales/" + sale + "/received", s, ""));
        assertEquals(alerts, notes.findByUserOrderByIdDesc(buyer).size());
        var receipt = payments.history(buyer, "s" + sale, PaymentStatus.PENDING).getFirst();
        assertEquals(200, call("/api/payments/" + receipt.id + "/refund", s, "{}"));
        assertEquals(true, controller.mine(() -> buyer.email).getFirst().refunded);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/sales").header("Authorization", b))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$[0].refunded").value(true));
    }
    @Test void freeSaleAndDeliveryCreateNoDebt() throws Exception {
        User seller = user(), buyer = user(), runner = user();
        runner.role = Role.DAY_SCHOLAR; users.save(runner);
        Item i = new Item(); i.title = "Free"; i.price = java.math.BigDecimal.ZERO; i.seller = seller; items.save(i);
        String s = token(seller), b = token(buyer), r = token(runner);
        assertEquals(200, call("/api/items/" + i.id + "/buy", b, ""));
        var sale = sales.findByItem(i).getFirst();
        assertEquals(java.math.BigDecimal.ZERO.setScale(2), sale.reservedPrice);
        assertEquals("Free", sale.reservedTitle);
        assertEquals(200, call("/api/sales/" + sale.id + "/confirm", s, ""));
        Errand e = new Errand(); e.requester = buyer; e.reward = java.math.BigDecimal.ZERO;
        e.details = "Notebook"; e.dropPoint = "Gate"; errands.save(e);
        for (String step : java.util.List.of("accept", "out", "delivered"))
            assertEquals(200, call("/api/errands/" + e.id + "/" + step, r, ""));
        assertEquals(0, payments.findByPayerOrPayeeOrderByIdDesc(buyer, buyer).size());
        assertEquals(403, call("/api/sales/" + sale.id + "/paid", b, "{\"ref\":\"example123\"}"));
        int before = notes.findByUserOrderByIdDesc(seller).size();
        String rating = "/api/sales/" + sale.id + "/rating/5";
        assertEquals(200, call(rating, b, "{}"));
        assertEquals(409, call(rating, b, "{}"));
        assertEquals(before + 1, notes.findByUserOrderByIdDesc(seller).size());
    }
}
