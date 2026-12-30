package com.campusconnect.backend;

import java.security.Principal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api/payments")
class PaymentController {
    private final Users users; private final Payments payments; private final Sales sales; private final Errands errands; private final TxnRefs refs; private final Notes notes;
    PaymentController(Users u, Payments p, Sales s, Errands e, TxnRefs t, Notes n) { users = u; payments = p; sales = s; errands = e; refs = t; notes = n; }
    private User me(Principal p) { return users.findByEmail(p.getName()).orElseThrow(); }
    private static void require(boolean ok) { if (!ok) throw new ResponseStatusException(HttpStatus.CONFLICT); }

    @GetMapping List<Payment> mine(Principal p, @RequestParam(required = false) String order) {
        return payments.history(me(p), order, PaymentStatus.PENDING);
    }

    @Transactional @PostMapping("/{id}/{action}") void act(@PathVariable Long id, @PathVariable String action, @RequestBody Map<String, String> body, Principal p) {
        User u = me(p); Payment x = payments.findById(id).orElseThrow();
        boolean payee = x.payee.id.equals(u.id);
        if (!payee && !x.payer.id.equals(u.id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String reason = body.getOrDefault("reason", "").trim();
        require(reason.length() <= 200);
        if (action.equals("reject")) {
            require(payee && x.status == PaymentStatus.SUBMITTED && !reason.isEmpty());
            x.status = PaymentStatus.REJECTED; x.reason = reason;
            Long order = Long.valueOf(x.orderKey.substring(1));
            if (x.orderKey.startsWith("s")) sales.findById(order).orElseThrow().paymentRef = null;
            else errands.findById(order).orElseThrow().paymentRef = null;
            payments.expect(x.orderKey, x.payer, x.payee, x.amount); // due again
            if (refs.existsById(x.ref)) refs.deleteById(x.ref); // lets the payer resubmit
        } else if (action.equals("refund")) {
            require(payee && x.status == PaymentStatus.VERIFIED);
            x.status = PaymentStatus.REFUNDED;
        } else {
            require(action.equals("dispute") && x.status != PaymentStatus.PENDING && x.dispute == null && !reason.isEmpty());
            x.dispute = reason;
        }
        x.updated = java.time.Instant.now();
        Live.payment(x);
        notes.save(new Note(payee ? x.payer : x.payee, "Payment " + action + " by " + u.name + (reason.isEmpty() ? "" : ": " + reason)));
    }
}
