package com.campusconnect.backend;

import java.security.Principal;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

// SecurityConfig restricts everything under /api/admin to ROLE_ADMIN.
@RestController @RequestMapping("/api/admin")
class AdminController {
    private final Users users; private final Items items; private final Sales sales; private final Errands errands; private final Payments payments; private final Logins logins; private final Audits audits; private final Admins admins;
    AdminController(Users u, Items i, Sales s, Errands e, Payments p, Logins l, Audits a, Admins ad) { users = u; items = i; sales = s; errands = e; payments = p; logins = l; audits = a; admins = ad; }
    private static Pageable page(int n) { return PageRequest.of(Math.max(n, 0), 20, Sort.by("id").descending()); }

    @GetMapping("/stats") Map<String, Long> stats() {
        return Map.of("users", users.count() - users.findAll().stream().filter(admins::is).count(), "suspended", users.countBySuspendedTrue(), "listings", items.count(),
            "reservations", sales.count(), "deliveries", errands.count(), "payments", payments.count());
    }
    @GetMapping("/users") List<Map<String, Object>> users(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page) {
        return users.students(q, admins.addresses(), page(page)).stream()
            .map(u -> Map.<String, Object>of("id", u.id, "name", u.name, "email", u.email, "suspended", u.suspended)).toList();
    }
    @GetMapping("/items") List<Item> items(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page) {
        return items.findByTitleContainingIgnoreCaseAndRemovedFalseAndSoldFalse(q, page(page)).getContent();
    }
    @org.springframework.beans.factory.annotation.Autowired private Reports reports;
    @GetMapping("/reports") List<Report> reports(@RequestParam(defaultValue = "0") int page) { return reports.findAll(page(page)).getContent(); }
    @GetMapping("/disputes") List<Payment> disputes() { return payments.findByDisputeNotNullOrderByIdDesc(); }
    @GetMapping("/audit") List<Audit> audit(@RequestParam(defaultValue = "0") int page) { return audits.findAll(page(page)).getContent(); }

    @org.springframework.beans.factory.annotation.Autowired private Ratings ratings;
    @org.springframework.beans.factory.annotation.Autowired private Notes notes;
    @GetMapping("/deliveries") List<Errand> deliveries(@RequestParam(defaultValue = "0") int page) { return errands.findAll(page(page)).getContent(); }
    @GetMapping("/reviews") List<Map<String, Object>> reviews(@RequestParam(defaultValue = "0") int page) {
        return ratings.findAll(page(page)).stream().map(r -> Map.<String, Object>of("id", r.id, "stars", r.stars,
            "comment", Objects.toString(r.comment, ""), "from", r.rater.name, "to", r.ratee.name)).toList();
    }
    // removes the text only; the star rating still counts
    @Transactional @PostMapping("/reviews/{id}/remove") void removeReview(@PathVariable Long id, @RequestBody Map<String, String> body, Principal p) {
        ratings.findById(id).orElseThrow().comment = null;
        audits.save(new Audit(p.getName(), "remove review " + id, reason(body)));
    }
    // records a decision; money is moved outside the app
    @Transactional @PostMapping("/disputes/{id}/resolve") void resolve(@PathVariable Long id, @RequestBody Map<String, String> body, Principal p) {
        Payment x = payments.findById(id).orElseThrow();
        if (x.dispute == null || x.resolution != null) throw new ResponseStatusException(HttpStatus.CONFLICT);
        x.resolution = reason(body);
        Live.payment(x);
        x.updated = java.time.Instant.now();
        for (User u : List.of(x.payer, x.payee)) notes.save(new Note(u, "Dispute on payment #" + id + " resolved: " + x.resolution));
        audits.save(new Audit(p.getName(), "resolve dispute " + id, x.resolution));
    }

    private static String reason(Map<String, String> body) {
        String r = body.getOrDefault("reason", "").trim();
        if (r.isEmpty() || r.length() > 200) throw new IllegalArgumentException();
        return r;
    }
    @Transactional @PostMapping("/users/{id}/{action}") void user(@PathVariable Long id, @PathVariable String action, @RequestBody Map<String, String> body, Principal p) {
        User u = users.findById(id).orElseThrow();
        boolean suspend = action.equals("suspend");
        if (!suspend && !action.equals("reactivate")) throw new IllegalArgumentException();
        if (suspend && admins.is(u)) throw new ResponseStatusException(HttpStatus.CONFLICT);
        u.suspended = suspend;
        if (suspend) logins.deleteAll(logins.findByUser(u));
        audits.save(new Audit(p.getName(), action + " user " + id, reason(body)));
    }
    @Transactional @PostMapping("/items/{id}/remove") void remove(@PathVariable Long id, @RequestBody Map<String, String> body, Principal p) {
        Item i = items.lock(id).orElseThrow();
        if (i.sold || i.removed) throw new ResponseStatusException(HttpStatus.CONFLICT);
        i.removed = true;
        sales.findByItem(i).stream().filter(s -> s.status == SaleStatus.REQUESTED).forEach(s -> {
            s.status = SaleStatus.DECLINED;
            Live.sale(s);
        });
        audits.save(new Audit(p.getName(), "remove item " + id, reason(body)));
    }
}
