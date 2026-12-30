package com.campusconnect.backend;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api")
class ApiController {
    record ItemIn(@NotBlank @Size(max = 200) String title, @Size(max = 1000) String description, @NotNull @PositiveOrZero BigDecimal price,
        @Pattern(regexp = "Books|Electronics|Furniture|Notes|Accessories|Other") String category,
        @Pattern(regexp = "New|Like New|Good|Used") String condition) {}
    record ErrandIn(@NotBlank @Size(max = 200) String details, @NotBlank @Size(max = 100) String dropPoint, @NotNull @PositiveOrZero BigDecimal reward, @Size(max = 200) String pickup) {}

    private final Users users; private final Items items; private final Errands errands; private final Notes notes; private final Sales sales;
    ApiController(Users u, Items i, Errands e, Notes n, Sales s) { users = u; items = i; errands = e; notes = n; sales = s; }

    @org.springframework.beans.factory.annotation.Autowired private ErrandEvents events;
    @org.springframework.beans.factory.annotation.Autowired private Payments payments;
    private User me(Principal p) { return users.findByEmail(p.getName()).orElseThrow(); }
    private static void require(boolean ok) { if (!ok) throw new ResponseStatusException(HttpStatus.FORBIDDEN); }

    private static org.springframework.data.domain.Pageable paged(int page, String sort, String price) {
        var order = org.springframework.data.domain.Sort.by("id").descending();
        if (sort.equals("low") || sort.equals("high"))
            order = org.springframework.data.domain.Sort.by(sort.equals("low") ? org.springframework.data.domain.Sort.Direction.ASC : org.springframework.data.domain.Sort.Direction.DESC, price).and(order);
        return org.springframework.data.domain.PageRequest.of(Math.max(0, Math.min(page, 10000)), 20, order);
    }
    private static Map<String, Object> slice(org.springframework.data.domain.Slice<?> s) { return Map.of("rows", s.getContent(), "more", s.hasNext()); }
    @GetMapping("/items") Map<String, Object> items(Principal p, @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String cat,
            @RequestParam(defaultValue = "") String cond, @RequestParam(required = false) BigDecimal max, @RequestParam(defaultValue = "false") boolean mine,
            @RequestParam(defaultValue = "false") boolean saved, @RequestParam(defaultValue = "new") String sort, @RequestParam(defaultValue = "0") int page) {
        User u = me(p); require(u.role == Role.HOSTELLER);
        return slice(items.search(u.id, mine, q.trim().toLowerCase(), cat, cond, max == null ? new BigDecimal("999999999999") : max,
            saved, sort.equals("relevant"), paged(page, sort, "price")));
    }
    @GetMapping("/errands/board") Map<String, Object> board(Principal p, @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "new") String sort, @RequestParam(defaultValue = "0") int page) {
        User u = me(p);
        return slice(errands.board(u.id, u.role == Role.HOSTELLER, Status.OPEN, java.time.Instant.now().minusSeconds(86400),
            q.trim().toLowerCase(), sort.equals("relevant"), paged(page, sort, "reward")));
    }
    @PostMapping("/items") Item add(@Valid @RequestBody ItemIn in, Principal p) {
        User u = me(p); require(u.role == Role.HOSTELLER && u.emailVerified);
        Item i = new Item(); i.seller = u;
        return save(i, in);
    }
    @Transactional @PutMapping("/items/{id}") Item edit(@PathVariable Long id, @Valid @RequestBody ItemIn in, Principal p) {
        Item i = own(id, p);
        require(!i.reserved);
        // Preserve the last known terms of legacy reservations before overwriting the listing.
        sales.findByItem(i).forEach(Sale::snapshot);
        return save(i, in);
    }
    @Transactional @DeleteMapping("/items/{id}") void remove(@PathVariable Long id, Principal p) {
        Item i = own(id, p); i.removed = true;
        sales.findByItem(i).stream().filter(s -> s.status == SaleStatus.REQUESTED).forEach(s -> {
            s.status = SaleStatus.DECLINED;
            Live.sale(s);
        });
    }
    private Item own(Long id, Principal p) {
        Item i = items.lock(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        require(i.seller.id.equals(me(p).id) && !i.sold && !i.removed);
        return i;
    }
    private Item save(Item i, ItemIn in) {
        i.title = in.title(); i.description = in.description(); i.price = in.price(); i.category = in.category(); i.condition = in.condition();
        return items.save(i);
    }

    // Open requests are visible to day scholars; otherwise only your own.
    @GetMapping("/errands") List<Errand> errands(Principal p) {
        User u = me(p);
        var rows = u.role == Role.HOSTELLER ? errands.findByRequesterIdOrderByIdDesc(u.id)
            : errands.forRunner(u.id, Status.OPEN, java.time.Instant.now().minusSeconds(86400));
        var refunded = payments.orderKeys(u, PaymentStatus.REFUNDED);
        rows.forEach(e -> e.refunded = refunded.contains("e" + e.id));
        return rows;
    }
    @Transactional @PostMapping("/errands") Errand request(@Valid @RequestBody ErrandIn in, Principal p) {
        User u = me(p); require(u.role == Role.HOSTELLER && u.emailVerified);
        Errand e = new Errand();
        e.requester = u; e.details = in.details(); e.dropPoint = in.dropPoint(); e.reward = in.reward();
        e.pickup = in.pickup() == null || in.pickup().isBlank() ? null : in.pickup().trim();
        errands.save(e);
        events.save(new ErrandEvent(e.id, "posted", null));
        Live.delivery(e);
        return e;
    }
    @Transactional @PostMapping("/errands/{id}/{action}") Errand act(@PathVariable Long id, @PathVariable String action, @RequestParam(required = false) String reason, @RequestParam(required = false) Integer eta, Principal p) {
        if (eta != null && (eta < 5 || eta > 240)) throw new IllegalArgumentException();
        User u = me(p);
        Errand e = errands.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        boolean mine = e.runner != null && e.runner.id.equals(u.id);
        if (action.equals("accept")) require(u.emailVerified);
        if (action.equals("accept") && u.role == Role.DAY_SCHOLAR && e.status == Status.OPEN && !e.isExpired()) { e.runner = u; e.status = Status.ACCEPTED; }
        else if (action.equals("pickup") && mine && e.status == Status.ACCEPTED && e.pickup != null && !e.pickedUp && !e.outForDelivery) e.pickedUp = true;
        else if (action.equals("out") && mine && e.status == Status.ACCEPTED && !e.outForDelivery && (e.pickedUp || e.pickup == null)) e.outForDelivery = true;
        else if (action.equals("cancel") && mine && e.status == Status.ACCEPTED && !e.pickedUp && !e.outForDelivery && reason != null && !reason.isBlank() && reason.length() <= 200) { e.runner = null; e.status = Status.OPEN; }
        else if (action.equals("delivered") && mine && e.status == Status.ACCEPTED && e.outForDelivery) { e.status = Status.DELIVERED; payments.expect("e" + e.id, e.requester, e.runner, e.reward); }
        else throw new ResponseStatusException(HttpStatus.CONFLICT);
        events.save(new ErrandEvent(e.id, action, action.equals("accept") ? eta : null));
        Live.delivery(e);
        Live.changed(e.requester, "notes");
        notes.save(new Note(e.requester, u.name + ": " + action + (action.equals("cancel") ? " (" + reason + ")" : "") + " \u2013 " + e.details));
        return errands.save(e);
    }

    @Transactional @DeleteMapping("/errands/{id}") void withdraw(@PathVariable Long id, Principal p) {
        Errand e = errands.findById(id).orElseThrow();
        require(e.requester.id.equals(me(p).id) && e.status == Status.OPEN);
        errands.delete(e);
        Live.delivery(e);
    }

    @ExceptionHandler({DataIntegrityViolationException.class, OptimisticLockingFailureException.class})
    @ResponseStatus(HttpStatus.CONFLICT) void conflict() {}
}
