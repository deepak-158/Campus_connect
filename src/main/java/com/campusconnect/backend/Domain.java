package com.campusconnect.backend;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

enum Role { HOSTELLER, DAY_SCHOLAR }
enum Status { OPEN, ACCEPTED, DELIVERED }

@Entity @Table(name = "users")
@org.hibernate.annotations.DynamicUpdate
class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String name;
    @Column(unique = true) @JsonIgnore public String email;
    @Column(unique = true) @JsonIgnore public String googleSubject;
    @JsonIgnore @Column(length = 1024) public String googlePhoto;
    @JsonIgnore public String avatarImage;
    @JsonIgnore public String college, course, branch;
    @JsonIgnore public Integer studyYear; // Legacy ordinal, never infer a calendar year from it.
    @JsonIgnore public Integer admissionYear;
    static boolean validAdmissionYear(Integer year) {
        return year != null && year >= 1900 && year <= java.time.Year.now(java.time.ZoneId.of("Asia/Kolkata")).getValue();
    }
    public String getAvatar() {
        return avatarImage != null ? "/api/images/" + avatarImage : Objects.toString(googlePhoto, "");
    }
    boolean hasStudentDetails() {
        return name != null && !name.isBlank() && college != null && !college.isBlank()
            && course != null && !course.isBlank() && branch != null && !branch.isBlank()
            && validAdmissionYear(admissionYear);
    }
    @JsonIgnore public String password;
    @JsonIgnore public String phone, code, purpose;
    @JsonIgnore public java.time.Instant codeExpiry;
    @JsonIgnore public int tries;
    @JsonIgnore public String qr;
    @JsonIgnore public boolean emailVerified, phoneVerified;
    @Enumerated(EnumType.STRING) public Role role;
    public boolean suspended;
    @JsonIgnore public Boolean muteChat, muteRatings;
}

@Entity
class Item {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String title;
    @Column(length = 1000) public String description;
    public BigDecimal price;
    @ManyToOne public User seller;
    public boolean sold, removed, reserved;
    public String photo;
    public String category;
    @Column(name = "item_condition") public String condition;
    @Version public long version;
}

@Entity
class Errand {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String details;
    public String dropPoint;
    public BigDecimal reward;
    @Enumerated(EnumType.STRING) public Status status = Status.OPEN;
    @ManyToOne public User requester;
    @ManyToOne public User runner;
    public boolean pickedUp, received, outForDelivery;
    public String pickup; // only for requests that involve collecting or buying something
    public java.time.Instant created = java.time.Instant.now();
    public boolean isExpired() { return status == Status.OPEN && created != null && !created.isAfter(java.time.Instant.now().minusSeconds(86400)); }
    @Transient public boolean refunded;
    public String paymentRef;
    @Version public long version;
}

interface Users extends JpaRepository<User, Long> {
    @org.springframework.data.jpa.repository.Query("""
        select u from User u where (u.emailVerified = false or u.suspended = true or lower(u.email) not in :admins)
        and (lower(u.name) like lower(concat('%', :term, '%')) or lower(u.email) like lower(concat('%', :term, '%')))""")
    org.springframework.data.domain.Slice<User> students(String term, List<String> admins, org.springframework.data.domain.Pageable page);
    long countBySuspendedTrue();
    Optional<User> findByEmail(String email);
    @org.springframework.data.jpa.repository.Lock(LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from User u where u.email = :email")
    Optional<User> lockByEmail(String email);
    Optional<User> findByGoogleSubject(String subject);
}

// One row per signed-in device. Only hashes are stored.
@Entity @Table(name = "logins")
class Login {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne public User user;
    @Column(unique = true) public String access;
    @Column(unique = true) public String refresh;
    public String previous, device;
    public java.time.Instant created = java.time.Instant.now(), accessExpiry, refreshExpiry;
    @Version public long version;
}
interface Logins extends JpaRepository<Login, Long> {
    Optional<Login> findByAccess(String hash); Optional<Login> findByRefresh(String hash); Optional<Login> findByPrevious(String hash);
    List<Login> findByUser(User u);
}
interface Items extends JpaRepository<Item, Long> {
    // row lock: simultaneous buyers are served one at a time
    @org.springframework.data.jpa.repository.Lock(LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select i from Item i where i.id = ?1")
    Optional<Item> lock(Long id);
    @org.springframework.data.jpa.repository.Query("""
        select i from Item i where i.sold = false and i.removed = false and i.seller.suspended = false
        and ((:mine = true and i.seller.id = :me) or (:mine = false and i.seller.id <> :me))
        and (:q = '' or lower(i.title) like concat('%', :q, '%') or lower(coalesce(i.description, '')) like concat('%', :q, '%'))
        and (:cat = '' or i.category = :cat) and (:cond = '' or i.condition = :cond) and i.price <= :max
        and (:saved = false or i.id in (select w.item.id from Wish w where w.user.id = :me))
        order by case when :rel = true and lower(i.title) like concat('%', :q, '%') then 0 else 1 end""")
    org.springframework.data.domain.Slice<Item> search(Long me, boolean mine, String q, String cat, String cond, BigDecimal max, boolean saved, boolean rel, org.springframework.data.domain.Pageable page);
    org.springframework.data.domain.Page<Item> findByTitleContainingIgnoreCaseAndRemovedFalseAndSoldFalse(String q, org.springframework.data.domain.Pageable page);
    boolean existsBySellerAndSoldFalseAndRemovedFalse(User seller);
}
interface Errands extends JpaRepository<Errand, Long> { boolean existsByPaymentRef(String ref);
    List<Errand> findByRequesterIdOrderByIdDesc(Long requester);
    @org.springframework.data.jpa.repository.Query("""
        select e from Errand e where e.runner.id = :me or (e.status = :open and e.requester.suspended = false
        and (e.created is null or e.created > :cutoff)) order by e.id desc""")
    List<Errand> forRunner(Long me, Status open, java.time.Instant cutoff);
    @org.springframework.data.jpa.repository.Query("""
        select e from Errand e where ((:host = true and e.requester.id = :me)
          or (:host = false and (e.runner.id = :me or (e.status = :open and e.requester.suspended = false and (e.created is null or e.created > :cutoff)))))
        and (:q = '' or lower(e.details) like concat('%', :q, '%') or lower(e.dropPoint) like concat('%', :q, '%'))
        order by case when :rel = true and lower(e.details) like concat('%', :q, '%') then 0 else 1 end""")
    org.springframework.data.domain.Slice<Errand> board(Long me, boolean host, Status open, java.time.Instant cutoff, String q, boolean rel, org.springframework.data.domain.Pageable page);
}

// One row per used UPI reference; the primary key blocks reuse, even by simultaneous requests.
@Entity class TxnRef implements org.springframework.data.domain.Persistable<String> {
    @Id String ref;
    TxnRef() {}
    TxnRef(String r) { ref = r; }
    public String getId() { return ref; }
    public boolean isNew() { return true; }
}
interface TxnRefs extends JpaRepository<TxnRef, String> {}

@Entity class Message {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne public User sender; @ManyToOne public User recipient;
    @Column(length = 1000) public String text;
    public String thread;
    public java.time.Instant readAt, deliveredAt;
    public String image;
    public boolean deleted;
    public java.time.Instant at = java.time.Instant.now();
}
@Entity class Note {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @JsonIgnore @ManyToOne public User user;
    public String text; public boolean seen;
    public java.time.Instant at = java.time.Instant.now();
    Note() {}
    Note(User u, String t) { user = u; text = t.length() > 255 ? t.substring(0, 255) : t; }
}
@Entity @Table(uniqueConstraints = {@UniqueConstraint(columnNames = {"errand_id", "rater_id"}), @UniqueConstraint(columnNames = {"sale_id", "rater_id"})})
class Rating {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne public Errand errand; @ManyToOne public Sale sale; @ManyToOne public User rater; @ManyToOne public User ratee;
    public int stars;
    @Column(name = "review_text", length = 500) public String comment;
}
interface Messages extends JpaRepository<Message, Long> {
    @org.springframework.data.jpa.repository.Query("select m from Message m where m.sender = ?1 or m.recipient = ?1 order by m.id desc")
    List<Message> recent(User u, org.springframework.data.domain.Pageable page);
    boolean existsBySenderIdAndRecipientId(Long from, Long to);
    List<Message> findByRecipientAndDeliveredAtIsNull(User user);
    List<Message> findByRecipientAndSenderIdAndThreadAndReadAtIsNull(User user, Long from, String thread);
}
interface Notes extends JpaRepository<Note, Long> { List<Note> findByUserOrderByIdDesc(User u); }
interface Ratings extends JpaRepository<Rating, Long> { List<Rating> findByRatee(User u); List<Rating> findByRater(User u); }
enum SaleStatus { REQUESTED, SOLD, DECLINED }
@Entity class Sale {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @JsonIgnore @ManyToOne public Item item;
    @ManyToOne public User buyer;
    @Enumerated(EnumType.STRING) public SaleStatus status = SaleStatus.REQUESTED;
    public String reservedTitle;
    public BigDecimal reservedPrice;
    void snapshot() {
        if (reservedTitle == null) reservedTitle = item.title;
        if (reservedPrice == null) reservedPrice = item.price;
    }
    String title() { return reservedTitle != null ? reservedTitle : item.title; }
    BigDecimal price() { return reservedPrice != null ? reservedPrice : item.price; }
    record ReservedItem(Long id, User seller, String title, BigDecimal price) {}
    @com.fasterxml.jackson.annotation.JsonProperty("item")
    public ReservedItem reservedItem() {
        return new ReservedItem(item.id, item.seller, title(), price());
    }
    @Transient public boolean refunded;
    public String paymentRef;
    public boolean received;
    public java.time.Instant created = java.time.Instant.now();
    @Version public long version;
}
interface Sales extends JpaRepository<Sale, Long> { List<Sale> findByStatusAndCreatedBefore(SaleStatus status, java.time.Instant cutoff); boolean existsByPaymentRef(String ref); List<Sale> findByItem(Item i); List<Sale> findByBuyerOrItemSellerOrderByIdDesc(User buyer, User seller); }
@Entity class Image {
    @Id public String id;
    public String type;
    @Column(columnDefinition = "MEDIUMBLOB") public byte[] data;
}
interface Images extends JpaRepository<Image, String> {}

// PENDING: money is due but no UPI reference yet. FAILED is reserved for a future gateway.
enum PaymentStatus { PENDING, SUBMITTED, VERIFIED, REJECTED, FAILED, REFUNDED }
@Entity class Payment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String orderKey; // s<saleId> or e<errandId>
    @ManyToOne public User payer; @ManyToOne public User payee;
    public BigDecimal amount;
    public String ref, reason, dispute, resolution;
    @Enumerated(EnumType.STRING) @Column(length = 20) public PaymentStatus status = PaymentStatus.SUBMITTED;
    public java.time.Instant created = java.time.Instant.now(), updated = created;
    @Version public long version;
    Payment() {}
    Payment(String k, User from, User to, BigDecimal a, String r) { orderKey = k; payer = from; payee = to; amount = a; ref = r; }
}
interface Payments extends JpaRepository<Payment, Long> {
    @org.springframework.data.jpa.repository.Query("select p.orderKey from Payment p where (p.payer = :user or p.payee = :user) and p.status = :status")
    Set<String> orderKeys(User user, PaymentStatus status);
    @org.springframework.data.jpa.repository.Query("select p from Payment p where (p.payer = :user or p.payee = :user) and (:key is null or p.orderKey = :key) and (p.status <> :pending or p.amount > 0) order by p.id desc")
    List<Payment> history(User user, String key, PaymentStatus pending);
    List<Payment> findByDisputeNotNullOrderByIdDesc();
    List<Payment> findByPayerOrPayeeOrderByIdDesc(User payer, User payee);
    List<Payment> findByOrderKeyAndStatus(String orderKey, PaymentStatus status);
    default void expect(String key, User from, User to, java.math.BigDecimal amount) {
        if (amount.signum() == 0) return;
        Payment p = new Payment(key, from, to, amount, null);
        p.status = PaymentStatus.PENDING;
        save(p);
    }
    // fills the pending row; orders that predate it get a new one
    default void submit(String key, User from, User to, java.math.BigDecimal amount, String ref) {
        Payment p = findByOrderKeyAndStatus(key, PaymentStatus.PENDING).stream().findFirst()
            .orElseGet(() -> new Payment(key, from, to, amount, ref));
        p.ref = ref; p.status = PaymentStatus.SUBMITTED; p.updated = java.time.Instant.now();
        save(p);
    }
    default void verify(String orderKey) {
        findByOrderKeyAndStatus(orderKey, PaymentStatus.SUBMITTED).forEach(p -> { p.status = PaymentStatus.VERIFIED; p.updated = java.time.Instant.now(); });
    }
}

@Entity class Audit {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String admin, action, reason;
    public java.time.Instant at = java.time.Instant.now();
    Audit() {}
    Audit(String who, String what, String why) { admin = who; action = what; reason = why; }
}
interface Audits extends JpaRepository<Audit, Long> {}
