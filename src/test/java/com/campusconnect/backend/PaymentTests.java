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
class PaymentTests {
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
    }
}
