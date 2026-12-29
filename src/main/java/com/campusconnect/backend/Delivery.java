package com.campusconnect.backend;

import jakarta.persistence.*;
import java.security.Principal;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

// Holds the errand's id rather than a relation, so a withdrawn request can still be deleted.
@Entity @Table(name = "errand_event")
class ErrandEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public Long errandId;
    public String action;
    public Integer etaMinutes;
    public java.time.Instant at = java.time.Instant.now();
    ErrandEvent() {}
    ErrandEvent(Long errand, String what, Integer eta) { errandId = errand; action = what; etaMinutes = eta; }
}
@Entity @Table(name = "runner_status")
class RunnerStatus {
    @Id public Long userId;
    public boolean available;
}
interface ErrandEvents extends JpaRepository<ErrandEvent, Long> { List<ErrandEvent> findByErrandIdOrderById(Long errandId); }
interface RunnerStatuses extends JpaRepository<RunnerStatus, Long> { long countByAvailableTrue(); }

@RestController @RequestMapping("/api")
class DeliveryController {
    private final Users users; private final Errands errands; private final ErrandEvents events; private final RunnerStatuses statuses;
    DeliveryController(Users u, Errands e, ErrandEvents ev, RunnerStatuses s) { users = u; errands = e; events = ev; statuses = s; }
    private User me(Principal p) { return users.findByEmail(p.getName()).orElseThrow(); }

    @GetMapping("/errands/{id}/history") List<ErrandEvent> history(@PathVariable Long id, Principal p) {
        User u = me(p); Errand e = errands.findById(id).orElseThrow();
        if (!e.requester.id.equals(u.id) && (e.runner == null || !e.runner.id.equals(u.id))) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return events.findByErrandIdOrderById(id);
    }
    @GetMapping("/runners") Map<String, Object> runners(Principal p) {
        boolean mine = statuses.findById(me(p).id).map(s -> s.available).orElse(false);
        return Map.of("available", mine, "count", statuses.countByAvailableTrue());
    }
    @PutMapping("/runners") void set(@RequestBody Map<String, Boolean> body, Principal p) {
        User u = me(p);
        if (u.role != Role.DAY_SCHOLAR) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        RunnerStatus s = new RunnerStatus(); s.userId = u.id; s.available = Boolean.TRUE.equals(body.get("available"));
        statuses.save(s);
    }
}
