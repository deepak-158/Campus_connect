package com.campusconnect.backend;

import java.security.Principal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api")
class SocialController {
    private final Users users; private final Messages messages; private final Notes notes; private final Ratings ratings; private final Errands errands; private final Sales sales; private final Items items;
    @org.springframework.beans.factory.annotation.Autowired private UserBlocks blocks;
    SocialController(Users u, Messages m, Notes n, Ratings r, Errands e, Sales s, Items i) { items = i; users = u; messages = m; notes = n; ratings = r; errands = e; sales = s; }
    private User me(Principal p) { return users.findByEmail(p.getName()).orElseThrow(); }

    @org.springframework.beans.factory.annotation.Autowired private MediaController media;
    @org.springframework.beans.factory.annotation.Autowired private Images images;
    @org.springframework.beans.factory.annotation.Autowired private jakarta.servlet.http.HttpServletRequest request;
    private void notifyChat(Message message) {
        request.setAttribute(Live.CHAT_USERS, Set.of(message.sender.id, message.recipient.id));
    }
    @GetMapping("/messages") List<Message> inbox(@RequestParam(defaultValue = "100") int limit, Principal p) {
        var list = new ArrayList<>(messages.recent(me(p), org.springframework.data.domain.PageRequest.of(0, Math.max(1, Math.min(limit, 2000)))));
        Collections.reverse(list);
        return list;
    }
    @Transactional @PostMapping("/messages/delivered") void delivered(Principal p) {
        User u = me(p);
        Set<Long> recipients = new HashSet<>();
        for (Message x : messages.findByRecipientAndDeliveredAtIsNull(u)) {
            x.deliveredAt = java.time.Instant.now();
            recipients.add(x.sender.id);
        }
        request.setAttribute(Live.CHAT_USERS, recipients);
    }
    @GetMapping("/me/prefs") Map<String, Boolean> prefs(Principal p) {
        User u = me(p);
        return Map.of("muteChat", Boolean.TRUE.equals(u.muteChat), "muteRatings", Boolean.TRUE.equals(u.muteRatings));
    }
    @PutMapping("/me/prefs") void setPrefs(@RequestBody Map<String, Boolean> body, Principal p) {
        User u = me(p); u.muteChat = body.get("muteChat"); u.muteRatings = body.get("muteRatings"); users.save(u);
    }
    @Transactional @PostMapping("/messages/read/{from}") void read(@PathVariable Long from, @RequestParam(required = false) String thread, Principal p) {
        User u = me(p);
        var unread = messages.findByRecipientAndSenderIdAndThreadAndReadAtIsNull(u, from, thread);
        unread.forEach(x -> x.readAt = java.time.Instant.now());
        if (!unread.isEmpty()) notifyChat(unread.getFirst());
    }
    @Transactional @PostMapping("/messages/{to}") void message(@PathVariable Long to, @RequestBody Map<String, String> m, @RequestParam(required = false) String thread, Principal p) {
        String text = m.getOrDefault("text", "").trim();
        if (text.isEmpty() || text.length() > 1000) throw new IllegalArgumentException();
        send(to, text, null, thread, p);
    }
    @Transactional @PostMapping("/messages/{to}/image") void picture(@PathVariable Long to, @RequestParam org.springframework.web.multipart.MultipartFile file,
            @RequestParam(required = false) String thread, Principal p) throws java.io.IOException {
        send(to, "", file, thread, p);
    }
    // the file is stored only after every permission check has passed
    private void send(Long to, String text, org.springframework.web.multipart.MultipartFile file, String thread, Principal p) {
        Message x = new Message();
        x.sender = me(p); x.recipient = users.findById(to).orElseThrow(); x.text = text;
        if (x.sender.id.equals(x.recipient.id)) throw new IllegalArgumentException();
        if (blocks.existsByBlockerAndBlocked(x.sender, x.recipient) || blocks.existsByBlockerAndBlocked(x.recipient, x.sender))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (thread == null) {
            // a general chat needs an earlier conversation, or a hosteller writing to someone with a live listing
            boolean known = messages.existsBySenderIdAndRecipientId(x.sender.id, to)
                || messages.existsBySenderIdAndRecipientId(to, x.sender.id);
            if (!known && !(x.sender.role == Role.HOSTELLER && items.existsBySellerAndSoldFalseAndRemovedFalse(x.recipient)))
                throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        } else {
            if (!thread.matches("[se][0-9]{1,18}")) throw new IllegalArgumentException();
            Long id = Long.valueOf(thread.substring(1));
            Set<Long> parties = new HashSet<>();
            if (thread.startsWith("s")) { Sale s = sales.findById(id).orElseThrow(); parties.add(s.buyer.id); parties.add(s.item.seller.id); }
            else { Errand e = errands.findById(id).orElseThrow(); parties.add(e.requester.id); if (e.runner != null) parties.add(e.runner.id); }
            if (!parties.contains(x.sender.id) || !parties.contains(x.recipient.id)) throw new IllegalArgumentException();
            x.thread = thread;
        }
        if (file != null) try { x.image = media.store(file); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        messages.save(x);
        notifyChat(x);
        if (!Boolean.TRUE.equals(x.recipient.muteChat)) notes.save(new Note(x.recipient, "New message from " + x.sender.name));
    }
    @Transactional @DeleteMapping("/messages/{id}") void unsend(@PathVariable Long id, Principal p) {
        Message x = messages.findById(id).orElseThrow();
        if (!x.sender.id.equals(me(p).id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        x.text = ""; x.deleted = true;
        notifyChat(x);
        if (x.image != null) { images.deleteById(x.image); x.image = null; }
    }
    @Transactional @PostMapping("/notes/{id}/seen") void seenOne(@PathVariable Long id, Principal p) {
        Note n = notes.findById(id).orElseThrow();
        if (!n.user.id.equals(me(p).id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        n.seen = true;
    }
    @GetMapping("/users/{id}/reviews") List<Map<String, Object>> reviews(@PathVariable Long id) {
        return ratings.findByRatee(users.findById(id).orElseThrow()).stream().filter(r -> r.comment != null)
            .map(r -> Map.<String, Object>of("id", r.id, "stars", r.stars, "comment", r.comment, "from", r.rater.name)).toList();
    }
    static String comment(Map<String, String> body) {
        String c = body == null ? "" : body.getOrDefault("comment", "").trim();
        if (c.length() > 500) throw new IllegalArgumentException();
        return c.isEmpty() ? null : c;
    }
    @GetMapping("/notes") List<Note> notes(Principal p) { return notes.findByUserOrderByIdDesc(me(p)); }
    @PostMapping("/notes/seen") void seen(Principal p) {
        var all = notes(p); all.forEach(n -> n.seen = true); notes.saveAll(all);
    }
    @GetMapping("/users/{id}/rating") Map<String, Object> rating(@PathVariable Long id) {
        var all = ratings.findByRatee(users.findById(id).orElseThrow());
        return Map.of("count", all.size(), "average", all.stream().mapToInt(r -> r.stars).average().orElse(0));
    }
    @Transactional @PostMapping("/errands/{id}/rating/{stars}") void rate(@PathVariable Long id, @PathVariable int stars, @RequestBody(required = false) Map<String, String> body, Principal p) {
        User u = me(p); Errand e = errands.findById(id).orElseThrow();
        boolean asked = e.requester.id.equals(u.id), ran = e.runner != null && e.runner.id.equals(u.id);
        if (stars < 1 || stars > 5 || e.status != Status.DELIVERED || !(asked || ran)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        Rating r = new Rating(); r.errand = e; r.rater = u; r.ratee = asked ? e.runner : e.requester; r.stars = stars; r.comment = comment(body);
        ratings.saveAndFlush(r);
        if (!Boolean.TRUE.equals(r.ratee.muteRatings)) notes.save(new Note(r.ratee, u.name + " rated you " + stars + " stars"));
        Live.changed(r.rater, "rated");
        Live.changed(r.ratee, "rating", "notes");
    }
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.CONFLICT) void twice() {}
}
