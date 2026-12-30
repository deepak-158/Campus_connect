package com.campusconnect.backend;

import java.io.IOException;
import java.security.Principal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api")
class MediaController {
    private final Users users; private final Items items; private final Sales sales; private final Errands errands; private final Images images; private final TxnRefs refs; private final Payments payments;
    MediaController(Users u, Items i, Sales s, Errands e, Images m, TxnRefs t, Payments ps) { payments = ps; users = u; items = i; sales = s; errands = e; images = m; refs = t; }
    private void claim(String ref) {
        require(!sales.existsByPaymentRef(ref) && !errands.existsByPaymentRef(ref), HttpStatus.CONFLICT);
        refs.saveAndFlush(new TxnRef(ref));
    }
    private User me(Principal p) { return users.findByEmail(p.getName()).orElseThrow(); }
    private static void require(boolean ok, HttpStatus s) { if (!ok) throw new ResponseStatusException(s); }

    String store(MultipartFile file) throws IOException {
        byte[] b = file.getBytes();
        boolean png = b.length > 8 && b[0] == (byte) 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
        boolean jpg = b.length > 3 && b[0] == (byte) 0xFF && b[1] == (byte) 0xD8 && b[2] == (byte) 0xFF;
        require((png || jpg) && b.length <= 2 * 1024 * 1024, HttpStatus.BAD_REQUEST);
        Image i = new Image(); i.id = UUID.randomUUID().toString(); i.type = png ? "image/png" : "image/jpeg"; i.data = b;
        return images.save(i).id;
    }
    @Transactional @PostMapping("/items/{id}/photo") void photo(@PathVariable Long id, @RequestParam MultipartFile file, Principal p) throws IOException {
        Item i = items.findById(id).orElseThrow();
        require(i.seller.id.equals(me(p).id) && !i.sold && !i.removed, HttpStatus.FORBIDDEN);
        replaceCover(i, file);
    }
    private void replaceCover(Item i, MultipartFile file) throws IOException {
        String old = i.photo;
        i.photo = store(file);
        if (old != null) images.deleteById(old);
    }
    @org.springframework.beans.factory.annotation.Autowired private ItemPhotos photos;
    private Item editable(Long id, Principal p) {
        Item i = items.lock(id).orElseThrow(); // locked so parallel uploads can't pass the limit
        require(i.seller.id.equals(me(p).id) && !i.sold && !i.removed, HttpStatus.FORBIDDEN);
        return i;
    }
    @GetMapping("/items/{id}/photos") List<String> extraPhotos(@PathVariable Long id) {
        return photos.findByItem(items.findById(id).orElseThrow()).stream().map(x -> x.image).toList();
    }
    @Transactional @PostMapping("/items/{id}/photos") void addPhoto(@PathVariable Long id, @RequestParam MultipartFile file, Principal p) throws IOException {
        Item i = editable(id, p);
        require(photos.findByItem(i).size() < 3, HttpStatus.BAD_REQUEST);
        ItemPhoto x = new ItemPhoto(); x.item = i; x.image = store(file); photos.save(x);
    }
    @Transactional @DeleteMapping("/items/{id}/photos") void clearPhotos(@PathVariable Long id, Principal p) {
        discardGallery(editable(id, p));
    }
    private void discardGallery(Item item) {
        var old = photos.findByItem(item);
        photos.deleteAll(old);
        old.forEach(x -> images.deleteById(x.image));
    }
    // Stage all new blobs in a single transaction before retiring the previous photos.
    @Transactional(rollbackFor = IOException.class)
    @PostMapping("/items/{id}/gallery")
    void gallery(@PathVariable Long id, @RequestParam(required = false) MultipartFile photo,
                 @RequestParam(required = false) List<MultipartFile> extra, Principal p) throws IOException {
        Item item = editable(id, p);
        require(extra == null || extra.size() <= 3, HttpStatus.BAD_REQUEST);
        if (photo != null) replaceCover(item, photo);
        if (extra != null && !extra.isEmpty()) {
            List<ItemPhoto> staged = new ArrayList<>();
            for (var file : extra) {
                ItemPhoto x = new ItemPhoto();
                x.item = item; x.image = store(file); staged.add(x);
            }
            discardGallery(item);
            photos.saveAll(staged);
        }
    }
    @Transactional @PostMapping("/me/qr") void qr(@RequestParam MultipartFile file, Principal p) throws IOException {
        User user = me(p);
        String old = user.qr;
        user.qr = store(file);
        if (old != null) images.deleteById(old);
    }

    // Unguessable ids, so <img> tags can load these without a token.
    @GetMapping("/images/{id}") ResponseEntity<byte[]> image(@PathVariable String id) {
        Image i = images.findById(id).orElseThrow();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(i.type)).body(i.data);
    }
    private static Map<String, Object> payment(User payee, java.math.BigDecimal amount) {
        require(amount.signum() > 0, HttpStatus.CONFLICT);
        require(payee.qr != null, HttpStatus.NOT_FOUND);
        return Map.of("name", payee.name, "amount", amount, "qr", payee.qr);
    }
    @GetMapping("/sales/{id}/payment") Map<String, Object> salePayment(@PathVariable Long id, Principal p) {
        Sale s = sales.findById(id).orElseThrow();
        require(s.status == SaleStatus.SOLD && s.buyer.id.equals(me(p).id), HttpStatus.FORBIDDEN);
        return payment(s.item.seller, s.item.price);
    }
    @Transactional @PostMapping("/sales/{id}/paid") void paid(@PathVariable Long id, @RequestBody Map<String, String> body, Principal p) {
        Sale s = sales.findById(id).orElseThrow();
        String ref = body.getOrDefault("ref", "").trim();
        require(s.status == SaleStatus.SOLD && s.buyer.id.equals(me(p).id) && s.paymentRef == null && s.item.price.signum() > 0, HttpStatus.FORBIDDEN);
        require(ref.matches("[A-Za-z0-9]{6,40}"), HttpStatus.BAD_REQUEST);
        claim(ref);
        s.paymentRef = ref;
        payments.submit("s" + s.id, s.buyer, s.item.seller, s.item.price, ref);
    }
    @Transactional @PostMapping("/errands/{id}/paid") void errandPaid(@PathVariable Long id, @RequestBody Map<String, String> body, Principal p) {
        Errand e = errands.findById(id).orElseThrow();
        String ref = body.getOrDefault("ref", "").trim();
        require(e.status == Status.DELIVERED && e.requester.id.equals(me(p).id) && e.paymentRef == null && e.reward.signum() > 0, HttpStatus.FORBIDDEN);
        require(ref.matches("[A-Za-z0-9]{6,40}"), HttpStatus.BAD_REQUEST);
        claim(ref);
        e.paymentRef = ref;
        payments.submit("e" + e.id, e.requester, e.runner, e.reward, ref);
    }
    @Transactional @PostMapping("/errands/{id}/received") void errandReceived(@PathVariable Long id, Principal p) {
        Errand e = errands.findById(id).orElseThrow();
        require(e.runner != null && e.runner.id.equals(me(p).id) && e.paymentRef != null, HttpStatus.FORBIDDEN);
        e.received = true;
        payments.verify("e" + e.id);
    }
    @GetMapping("/errands/{id}/payment") Map<String, Object> errandPayment(@PathVariable Long id, Principal p) {
        Errand e = errands.findById(id).orElseThrow();
        require(e.status == Status.DELIVERED && e.requester.id.equals(me(p).id), HttpStatus.FORBIDDEN);
        return payment(e.runner, e.reward);
    }
}
