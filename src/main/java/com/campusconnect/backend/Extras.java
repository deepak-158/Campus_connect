package com.campusconnect.backend;

import jakarta.persistence.*;
import java.security.Principal;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.web.bind.annotation.*;

@Entity @Table(name = "wish", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "item_id"}))
class Wish {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne public User user; @ManyToOne public Item item;
}
@Entity @Table(name = "item_photo")
class ItemPhoto {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne public Item item;
    public String image;
}
interface Wishes extends JpaRepository<Wish, Long> { List<Wish> findByUser(User u); }
interface ItemPhotos extends JpaRepository<ItemPhoto, Long> { List<ItemPhoto> findByItem(Item i); }

@RestController @RequestMapping("/api/wishlist")
class WishlistController {
    private final Users users; private final Items items; private final Wishes wishes;
    WishlistController(Users u, Items i, Wishes w) { users = u; items = i; wishes = w; }
    private User me(Principal p) { return users.findByEmail(p.getName()).orElseThrow(); }

    @GetMapping List<Long> saved(Principal p) { return wishes.findByUser(me(p)).stream().map(w -> w.item.id).toList(); }
    @PostMapping("/{itemId}") void save(@PathVariable Long itemId, Principal p) {
        User u = me(p); Item i = items.findById(itemId).orElseThrow();
        if (wishes.findByUser(u).stream().anyMatch(w -> w.item.id.equals(itemId))) return;
        Wish w = new Wish(); w.user = u; w.item = i; wishes.save(w);
    }
    @DeleteMapping("/{itemId}") void unsave(@PathVariable Long itemId, Principal p) {
        wishes.deleteAll(wishes.findByUser(me(p)).stream().filter(w -> w.item.id.equals(itemId)).toList());
    }
}
