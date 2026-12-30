package com.campusconnect.backend;

import java.security.Principal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api")
class SalesController {
    private final Users users; private final Items items; private final Sales sales; private final Notes notes; private final Ratings ratings; private final Payments payments;
    SalesController(Users u, Items i, Sales s, Notes n, Ratings r, Payments ps) { payments = ps; users = u; items = i; sales = s; notes = n; ratings = r; }
    private User me(Principal p) { return users.findByEmail(p.getName()).orElseThrow(); }
    private static void require(boolean ok) { if (!ok) throw new ResponseStatusException(HttpStatus.CONFLICT); }

    // unanswered reservations lapse after 48 hours
    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 600_000)
    @Transactional void expire() {
        for (Sale s : sales.findByStatusAndCreatedBefore(SaleStatus.REQUESTED, java.time.Instant.now().minusSeconds(172800))) {
            s.status = SaleStatus.DECLINED; s.item.reserved = false;
            notes.save(new Note(s.buyer, "Reservation expired: " + s.title()));
        }
    }
    @GetMapping("/sales") List<Sale> mine(Principal p) {
        User u = me(p);
        var rows = sales.findByBuyerOrItemSellerOrderByIdDesc(u, u);
        var refunded = payments.orderKeys(u, PaymentStatus.REFUNDED);
        rows.forEach(s -> s.refunded = refunded.contains("s" + s.id));
        return rows;
    }

    @Transactional @PostMapping("/items/{id}/buy") void buy(@PathVariable Long id, Principal p) {
        User u = me(p); Item i = items.lock(id).orElseThrow();
        if (!u.emailVerified) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        require(u.role == Role.HOSTELLER && !i.reserved && !i.sold && !i.removed && !i.seller.suspended && !i.seller.id.equals(u.id));
        i.reserved = true;
        Sale s = new Sale(); s.item = i; s.buyer = u;
        s.snapshot();
        sales.save(s);
        Live.sale(s);
        Live.changed(i.seller, "notes");
        notes.save(new Note(i.seller, u.name + " wants to buy " + i.title));
    }
    // The seller confirms a sale; either side can call off a pending request.
    @Transactional @PostMapping("/sales/{id}/{action}") void act(@PathVariable Long id, @PathVariable String action, Principal p) {
        User u = me(p); Sale s = sales.findById(id).orElseThrow();
        boolean seller = s.item.seller.id.equals(u.id);
        require(s.status == SaleStatus.REQUESTED && (seller || s.buyer.id.equals(u.id)));
        if (action.equals("confirm")) {
            require(seller && !s.item.sold && !s.item.removed);
            s.item.sold = true;
            sales.findByItem(s.item).stream().filter(o -> o.status == SaleStatus.REQUESTED && !o.id.equals(s.id))
                .forEach(o -> { o.status = SaleStatus.DECLINED; Live.sale(o); });
            s.status = SaleStatus.SOLD;
            payments.expect("s" + s.id, s.buyer, s.item.seller, s.price());
        } else { require(action.equals("decline")); s.status = SaleStatus.DECLINED; s.item.reserved = false; }
        User recipient = seller ? s.buyer : s.item.seller;
        notes.save(new Note(recipient, s.title() + ": " + s.status.name().toLowerCase()));
        Live.sale(s);
        Live.changed(recipient, "notes");
    }
    @Transactional @PostMapping("/sales/{id}/received") void received(@PathVariable Long id, Principal p) {
        Sale s = sales.findById(id).orElseThrow();
        require(s.item.seller.id.equals(me(p).id) && s.paymentRef != null);
        if (s.received) return;
        s.received = true;
        payments.verify("s" + s.id);
        notes.save(new Note(s.buyer, "Payment confirmed for " + s.title()));
        Live.sale(s);
        Live.changed(s.buyer, "notes");
    }
    @Transactional @PostMapping("/sales/{id}/rating/{stars}") void rate(@PathVariable Long id, @PathVariable int stars, @RequestBody(required = false) Map<String, String> body, Principal p) {
        User u = me(p); Sale s = sales.findById(id).orElseThrow();
        boolean seller = s.item.seller.id.equals(u.id);
        require(stars >= 1 && stars <= 5 && s.status == SaleStatus.SOLD && (seller || s.buyer.id.equals(u.id)));
        Rating r = new Rating(); r.sale = s; r.rater = u; r.ratee = seller ? s.buyer : s.item.seller; r.stars = stars; r.comment = SocialController.comment(body);
        ratings.saveAndFlush(r);
        if (!Boolean.TRUE.equals(r.ratee.muteRatings)) notes.save(new Note(r.ratee, u.name + " rated you " + stars + " stars"));
        Live.changed(r.rater, "rated");
        Live.changed(r.ratee, "rating", "notes");
    }
    @GetMapping("/ratings/mine") List<String> rated(Principal p) {
        return ratings.findByRater(me(p)).stream().map(r -> r.sale != null ? "s" + r.sale.id : "e" + r.errand.id).toList();
    }
    @ExceptionHandler({org.springframework.dao.DataIntegrityViolationException.class, org.springframework.dao.OptimisticLockingFailureException.class})
    @ResponseStatus(HttpStatus.CONFLICT) void conflict() {}
}
