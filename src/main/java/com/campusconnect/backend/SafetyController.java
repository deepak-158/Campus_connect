package com.campusconnect.backend;

import jakarta.persistence.*;
import java.security.Principal;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.web.bind.annotation.*;

@Entity @Table(uniqueConstraints = @UniqueConstraint(columnNames = {"reporter_id", "target"}))
class Report {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne public User reporter;
    public String target, reason; // item, user, errand or review, then :<id>
    public java.time.Instant at = java.time.Instant.now();
}
@Entity @Table(uniqueConstraints = @UniqueConstraint(columnNames = {"blocker_id", "blocked_id"}))
class UserBlock {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne public User blocker; @ManyToOne public User blocked;
}
interface Reports extends JpaRepository<Report, Long> {}
interface UserBlocks extends JpaRepository<UserBlock, Long> {
    List<UserBlock> findByBlocker(User u);
    boolean existsByBlockerAndBlocked(User blocker, User blocked);
}

@RestController @RequestMapping("/api")
class SafetyController {
    private final Users users; private final Items items; private final Reports reports; private final UserBlocks blocks;
    @org.springframework.beans.factory.annotation.Autowired private Errands errands;
    @org.springframework.beans.factory.annotation.Autowired private Ratings ratings;
    SafetyController(Users u, Items i, Reports r, UserBlocks b) { users = u; items = i; reports = r; blocks = b; }
    private User me(Principal p) { return users.findByEmail(p.getName()).orElseThrow(); }

    @PostMapping("/reports/{type}/{id}") void report(@PathVariable String type, @PathVariable Long id, @RequestBody Map<String, String> body, Principal p) {
        User u = me(p); String reason = body.getOrDefault("reason", "").trim();
        User owner = type.equals("item") ? items.findById(id).orElseThrow().seller : type.equals("user") ? users.findById(id).orElseThrow()
            : type.equals("review") ? ratings.findById(id).orElseThrow().rater
            : type.equals("errand") ? otherParty(errands.findById(id).orElseThrow(), u) : null;
        if (owner == null || owner.id.equals(u.id) || reason.isEmpty() || reason.length() > 200) throw new IllegalArgumentException();
        Report r = new Report(); r.reporter = u; r.target = type + ":" + id; r.reason = reason;
        reports.save(r); // a second report of the same target is rejected by the constraint
    }
    // only the requester and the runner can raise a delivery problem
    private static User otherParty(Errand e, User u) {
        if (e.requester.id.equals(u.id)) return e.runner;
        return e.runner != null && e.runner.id.equals(u.id) ? e.requester : null;
    }
    @GetMapping("/blocks") List<User> blocked(Principal p) { return blocks.findByBlocker(me(p)).stream().map(b -> b.blocked).toList(); }
    @PostMapping("/blocks/{id}") void block(@PathVariable Long id, Principal p) {
        User u = me(p), other = users.findById(id).orElseThrow();
        if (u.id.equals(id)) throw new IllegalArgumentException();
        if (blocks.existsByBlockerAndBlocked(u, other)) return;
        UserBlock b = new UserBlock(); b.blocker = u; b.blocked = other; blocks.save(b);
    }
    @DeleteMapping("/blocks/{id}") void unblock(@PathVariable Long id, Principal p) {
        blocks.deleteAll(blocks.findByBlocker(me(p)).stream().filter(b -> b.blocked.id.equals(id)).toList());
    }
}
