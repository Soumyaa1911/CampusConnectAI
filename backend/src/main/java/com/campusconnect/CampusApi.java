
package com.campusconnect;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import java.nio.file.*;
import java.io.*;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.core.io.*;
import org.springframework.transaction.support.TransactionTemplate;

@RestController
@RequestMapping("/api")
@Transactional
public class CampusApi {

    @PersistenceContext
    EntityManager em;

    private final SecurityConfig security;
    private final PasswordEncoder passwords;
    private final PasswordResetService passwordResetService;
    private final Path uploads;
    private final TransactionTemplate tx;

    public CampusApi(
            SecurityConfig security,
            PasswordEncoder passwords,
            PasswordResetService passwordResetService,
            @Value("${app.upload-dir}") String uploads,
            TransactionTemplate tx) {

        this.security = security;
        this.passwords = passwords;
        this.passwordResetService = passwordResetService;
        this.uploads = Path.of(uploads).toAbsolutePath().normalize();
        this.tx = tx;
    }

    static ResponseStatusException bad(String m) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, m);
    }

    static ResponseStatusException conflict(String m) {
        return new ResponseStatusException(HttpStatus.CONFLICT, m);
    }

    static void admin(SecurityConfig.Identity i) {
        if (!"ADMIN".equals(i.role()))
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Administrator access required.");
    }

    static void student(SecurityConfig.Identity i) {
        if (!"STUDENT".equals(i.role()))
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Student access required.");
    }

    static String field(Map<String, String> m, String key, int max) {
        String v = m.get(key);
        if (v == null || v.isBlank() || v.trim().length() > max)
            throw bad(key + " is required (maximum " + max + " characters).");
        return v.trim();
    }

    static String email(Map<String, String> m, String role) {
        String e = field(m, "email", 190).toLowerCase(Locale.ROOT);

        if (!e.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))
            throw bad("Enter a valid email address.");

        if (role.equals("STUDENT") && !e.matches("^[a-z].*"))
            throw bad("Invalid User Email! User email addresses must start with a letter. Please select the correct account type.");

        if (role.equals("ADMIN") && !e.matches("^[a-z].*"))
            throw bad("Admin email addresses must start with a letter.");

        return e;
    }

    static String userType(Map<String, String> m) {
        String type = field(m, "userType", 30);
        if (!Set.of("STUDENT", "FACULTY", "NON_TEACHING_STAFF").contains(type))
            throw bad("Select Student, Faculty, or Non-Teaching Staff.");
        return type;
    }

    static String mobileNumber(Map<String, String> m) {
        String number = field(m, "mobileNumber", 10);
        if (!number.matches("^[0-9]{10}$"))
            throw bad("Enter a 10-digit mobile number.");
        return number;
    }

    static String department(Map<String, String> m) {
        String department = field(m, "department", 10);
        if (!Set.of("AIML", "CSE", "CS", "DS", "ECE", "MECH", "CIVIL", "IOT").contains(department))
            throw bad("Select a valid department.");
        return department;
    }

    static void strength(String p) {
        if (p == null || p.length() < 8
                || p.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72
                || !p.matches(".*[A-Za-z].*")
                || !p.matches(".*[0-9].*"))
            throw bad("Password must have 8–72 bytes, including a letter and a number.");
    }

    static Map<String, Object> map(Object... items) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int j = 0; j < items.length; j += 2)
            m.put((String) items[j], items[j + 1]);
        return m;
    }

    <T> T get(Class<T> c, Long id) {
        T obj = em.find(c, id);
        if (obj == null)
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Record not found.");
        return obj;
    }

    <T> T lock(Class<T> c, Long id) {
        T obj = em.find(c, id, LockModeType.PESSIMISTIC_WRITE);
        if (obj == null)
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Record not found.");
        return obj;
    }

    Account byEmail(String e) {
        return em.createQuery(
                "from Account where email=:e", Account.class)
            .setParameter("e", e)
            .getResultStream()
            .findFirst()
            .orElse(null);
    }

    List<Account> students() {
        return em.createQuery(
                "from Account where role='STUDENT' order by createdAt desc",
                Account.class).getResultList();
    }

    List<Report> reports(String status) {
        return em.createQuery(
                "from Report where status=:s order by createdAt desc",
                Report.class)
            .setParameter("s", status)
            .getResultList();
    }

    List<Report> active() {
        return em.createQuery(
                "from Report where status='OPEN' and expiresAt>:now order by createdAt desc",
                Report.class)
            .setParameter("now", LocalDateTime.now())
            .getResultList();
    }

    Map<String, Object> person(Account a, boolean privateInfo) {
        var m = map(
                "id", a.id,
                "fullName", a.fullName,
                "department", a.department,
                "academicYear", a.academicYear,
                "userType", a.userType,
                "role", a.role,
                "createdAt", a.createdAt);

        if (privateInfo) {
            m.put("email", a.email);
            m.put("mobileNumber", a.mobileNumber);
        }

        return m;
    }

    Map<String, Object> report(Report c, boolean privateInfo) {
        var m = map(
                "id", c.id,
                "title", c.title,
                "location", c.location,
                "description", c.description,
                "status", c.status,
                "createdAt", c.createdAt,
                "updatedAt", c.updatedAt,
                "resolvedAt", c.resolvedAt,
                "expiresAt", c.expiresAt,
                "student", person(get(Account.class, c.studentId), privateInfo));

        if (privateInfo) {
            m.put("foundItemId",
                    em.createQuery(
                            "select f.id from FoundItem f where f.reportId=:c",
                            Long.class)
                      .setParameter("c", c.id)
                      .getResultStream()
                      .findFirst()
                      .orElse(null));
        }

        return m;
    }

    List<Map<String, Object>> history(Long id, boolean privateInfo) {
        List<Map<String, Object>> rows = new ArrayList<>();

        em.createQuery(
                "from Report where studentId=:id order by createdAt desc",
                Report.class)
            .setParameter("id", id)
            .getResultList()
            .forEach(c -> rows.add(report(c, privateInfo)));

        em.createQuery(
                "from ExpiredReport where studentId=:id order by createdAt desc",
                ExpiredReport.class)
            .setParameter("id", id)
            .getResultList()
            .forEach(c -> rows.add(map(
                    "id", c.id,
                    "title", c.title,
                    "status", "EXPIRED",
                    "createdAt", c.createdAt,
                    "expiresAt", c.expiredAt)));

        return rows;
    }

    @Bean
    ApplicationRunner initialAdmin(
            @Value("${app.admin-email}") String e,
            @Value("${app.admin-password}") String p) {

        return args -> {
            if (e.isBlank() && p.isBlank()) return;

            tx.executeWithoutResult(s -> {
                String address = email(Map.of("email", e), "ADMIN");
                strength(p);

                Account existing = byEmail(address);

                if (existing != null) {
                    if (!"ADMIN".equals(existing.role))
                        throw new IllegalStateException(
                                "Admin email already belongs to a student.");
                    return;
                }

                Account a = new Account();
                a.email = address;
                a.fullName = "Campus Administrator";
                a.password = passwords.encode(p);
                a.role = "ADMIN";
                a.createdAt = LocalDateTime.now();

                em.persist(a);
            });
        };
    }

    // ================= PASSWORD RESET APIs =================

    @PostMapping("/auth/forgot-password")
    public Object forgotPassword(@RequestBody Map<String, String> m) {

        String e = m.get("email");

        if (e != null && e.length() <= 190
                && e.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {

            passwordResetService.requestReset(e.trim());
        }

        // Same response whether the account exists or not.
        return map(
                "message",
                "If an account exists for that email, a password reset link has been sent.");
    }

    @PostMapping("/auth/reset-password")
    public Object resetPassword(@RequestBody Map<String, String> m) {

        String token = m.get("token");
        String newPassword = m.get("password");

        passwordResetService.resetPassword(token, newPassword);

        return map(
                "message",
                "Password reset successful. Please log in with your new password.");
    }

    // ================= AUTHENTICATION =================

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Object register(@RequestBody Map<String, String> m) {

        if (!"STUDENT".equals(m.get("role")))
            throw bad("Only user accounts may register.");

        String e = email(m, "STUDENT");
        String type = userType(m);
        String mobile = mobileNumber(m);
        String p = m.getOrDefault("password", "");

        strength(p);

        if (!p.equals(m.get("confirmPassword")))
            throw bad("Passwords do not match.");

        if (byEmail(e) != null)
            throw conflict("Email is already registered.");

        Account a = new Account();
        a.fullName = field(m, "fullName", 120);
        a.email = e;
        a.password = passwords.encode(p);
        a.department = department(m);
        a.academicYear = type.equals("STUDENT")
                ? field(m, "academicYear", 30)
                : null;
        a.userType = type;
        a.mobileNumber = mobile;
        a.createdAt = LocalDateTime.now();
        a.role = "STUDENT";

        em.persist(a);
        em.flush();

        return person(a, true);
    }

    @PostMapping("/auth/login")
    public Object login(@RequestBody Map<String, String> m) {

        String role = m.get("role");

        if (!Set.of("STUDENT", "ADMIN").contains(role == null ? "" : role))
            throw bad("Select an account type.");

        Account a = byEmail(email(m, role));

        if (a == null
                || !passwords.matches(
                        Objects.toString(m.get("password"), ""), a.password)
                || !role.equals(a.role)) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Incorrect email, password or account type.");
        }

        return map("token", security.token(a), "user", person(a, true));
    }

    @GetMapping("/students/me")
    public Object me(@AuthenticationPrincipal SecurityConfig.Identity i) {
        return person(get(Account.class, i.id()), true);
    }

    @GetMapping("/students")
    public Object listStudents(@AuthenticationPrincipal SecurityConfig.Identity i) {
        admin(i);

        return students().stream().map(a -> {
            var p = person(a, true);
            var history = history(a.id, true);

            p.put("reportCount", history.size());
            p.put("solvedCount",
                    history.stream()
                            .filter(c -> "SOLVED".equals(c.get("status")))
                            .count());

            return p;
        }).toList();
    }

    @DeleteMapping("/students/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteStudent(
            @AuthenticationPrincipal SecurityConfig.Identity i,
            @PathVariable Long id) {
        admin(i);

        Account account = em.find(Account.class, id);
        if (account == null || !"STUDENT".equals(account.role))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found.");

        List<Long> reportIds = em.createQuery(
                "select r.id from Report r where r.studentId=:id", Long.class)
            .setParameter("id", id)
            .getResultList();

        em.createQuery("delete from EmailNotice n where n.studentId=:id")
            .setParameter("id", id)
            .executeUpdate();

        if (!reportIds.isEmpty()) {
            List<Long> foundItemIds = em.createQuery(
                    "select f.id from FoundItem f where f.reportId in :reportIds",
                    Long.class)
                .setParameter("reportIds", reportIds)
                .getResultList();

            if (!foundItemIds.isEmpty()) {
                em.createQuery("delete from EmailNotice n where n.foundItemId in :itemIds")
                    .setParameter("itemIds", foundItemIds)
                    .executeUpdate();
                em.createQuery("delete from FoundItem f where f.id in :itemIds")
                    .setParameter("itemIds", foundItemIds)
                    .executeUpdate();
            }

            em.createQuery("delete from Report r where r.id in :reportIds")
                .setParameter("reportIds", reportIds)
                .executeUpdate();
        }

        em.createQuery("delete from ExpiredReport r where r.studentId=:id")
            .setParameter("id", id)
            .executeUpdate();
        em.remove(account);
    }

    @GetMapping("/students/{id}")
    public Object studentProfile(
            @AuthenticationPrincipal SecurityConfig.Identity i,
            @PathVariable Long id) {

        Account a = get(Account.class, id);

        if (!"STUDENT".equals(a.role))
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Student not found.");

        return person(a, i.role().equals("ADMIN") || id.equals(i.id()));
    }

    @GetMapping("/students/{id}/reports")
    public Object studentHistory(
            @AuthenticationPrincipal SecurityConfig.Identity i,
            @PathVariable Long id) {

        if (!i.role().equals("ADMIN") && !id.equals(i.id()))
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Private report history.");

        return history(id, true);
    }

    @PostMapping("/lost-reports")
    @ResponseStatus(HttpStatus.CREATED)
    public Object report(
            @AuthenticationPrincipal SecurityConfig.Identity i,
            @RequestBody Map<String, String> m) {

        student(i);

        Report c = new Report();
        c.studentId = i.id();
        c.title = field(m, "title", 150);
        c.location = field(m, "location", 180);
        c.description = field(m, "description", 2000);
        c.status = "OPEN";
        c.createdAt = c.updatedAt = LocalDateTime.now();
        c.expiresAt = c.createdAt.plusDays(30);

        em.persist(c);
        em.flush();

        return report(c, false);
    }

    @GetMapping("/lost-reports")
    public Object list(@AuthenticationPrincipal SecurityConfig.Identity i) {
        return active().stream()
                .map(c -> report(c, i.role().equals("ADMIN")))
                .toList();
    }

    @GetMapping("/lost-reports/my")
    public Object mine(@AuthenticationPrincipal SecurityConfig.Identity i) {
        student(i);
        return history(i.id(), true);
    }

    @GetMapping("/lost-reports/{id}")
    public Object details(
            @AuthenticationPrincipal SecurityConfig.Identity i,
            @PathVariable Long id) {

        Report c = get(Report.class, id);

        boolean privileged =
                i.role().equals("ADMIN") || c.studentId.equals(i.id());

        if (!privileged
                && (!c.status.equals("OPEN")
                || !c.expiresAt.isAfter(LocalDateTime.now())))
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Report not found.");

        return report(c, privileged);
    }

    @GetMapping({
            "/lost-reports/status/{status}",
            "/admin/lost-reports/{status}"
    })
    public Object byStatus(
            @AuthenticationPrincipal SecurityConfig.Identity i,
            @PathVariable String status) {

        admin(i);

        String s = status.toUpperCase(Locale.ROOT);

        if (s.equals("EXPIRED")) {
            return em.createQuery(
                    "from ExpiredReport order by expiredAt desc",
                    ExpiredReport.class)
                .getResultList()
                .stream()
                .map(c -> map(
                        "id", c.id,
                        "title", c.title,
                        "student", person(get(Account.class, c.studentId), true),
                        "status", "EXPIRED",
                        "createdAt", c.createdAt,
                        "expiresAt", c.expiredAt))
                .toList();
        }

        if (!Set.of("OPEN", "SOLVED").contains(s))
            throw bad("Invalid status.");

        return (s.equals("OPEN") ? active() : reports(s))
                .stream()
                .map(c -> report(c, true))
                .toList();
    }

    @GetMapping("/lost-reports/solved")
    public Object solved(@AuthenticationPrincipal SecurityConfig.Identity i) {
        return byStatus(i, "SOLVED");
    }

    @GetMapping("/lost-reports/expired")
    public Object expired(@AuthenticationPrincipal SecurityConfig.Identity i) {
        return byStatus(i, "EXPIRED");
    }

    @PostMapping("/lost-reports/{id}/alert")
    public Object alertReport(
            @AuthenticationPrincipal SecurityConfig.Identity i,
            @PathVariable Long id) {

        admin(i);

        Long f = em.createQuery(
                "select f.id from FoundItem f where f.reportId=:id",
                Long.class)
            .setParameter("id", id)
            .getResultStream()
            .findFirst()
            .orElseThrow(() -> bad("Confirm a found-item match first."));

        return alert(f);
    }

    @PostMapping("/found-items")
    @ResponseStatus(HttpStatus.CREATED)
    public Object found(@RequestBody Map<String, String> m) {

        FoundItem f = new FoundItem();
        f.title = field(m, "title", 150);
        f.location = field(m, "location", 180);
        f.description = field(m, "description", 2000);

        try {
            f.dateFound = LocalDate.parse(field(m, "dateFound", 10));
        } catch (Exception ex) {
            throw bad("Enter a valid found date.");
        }

        if (f.dateFound.isAfter(LocalDate.now()))
            throw bad("Found date cannot be in the future.");

        f.status = "UNCLAIMED";
        f.createdAt = LocalDateTime.now();

        em.persist(f);
        em.flush();

        return f;
    }

    @GetMapping("/found-items")
    public Object foundList() {
        return em.createQuery(
                "from FoundItem order by createdAt desc",
                FoundItem.class).getResultList();
    }

    @GetMapping("/found-items/{id}")
    public Object foundOne(@PathVariable Long id) {
        return get(FoundItem.class, id);
    }

    @GetMapping("/found-items/{id}/matches")
    public Object matches(@PathVariable Long id) {

        FoundItem f = get(FoundItem.class, id);

        return active().stream().map(c -> {
            var score = Matching.compare(c, f);
            return map(
                    "report", report(c, true),
                    "score", score.score(),
                    "reasons", score.reasons());
        })
        .sorted(Comparator.comparingInt(
                m -> -(Integer) m.get("score")))
        .toList();
    }

    @PostMapping({
            "/found-items/{id}/confirm",
            "/found-items/{id}/confirm-match"
    })
    public Object confirm(
            @PathVariable Long id,
            @RequestBody Map<String, Long> body) {

        if (body.get("reportId") == null)
            throw bad("Select a report.");

        FoundItem f = lock(FoundItem.class, id);
        Report c = lock(Report.class, body.get("reportId"));

        if (!f.status.equals("UNCLAIMED")
                || !c.status.equals("OPEN")
                || !c.expiresAt.isAfter(LocalDateTime.now()))
            throw conflict("Item or report is no longer available.");

        if (f.reportId != null && !f.reportId.equals(c.id))
            throw conflict("A match has already been confirmed for this item.");

        long other = em.createQuery(
                "select count(f) from FoundItem f where f.reportId=:c and f.id<>:id",
                Long.class)
            .setParameter("c", c.id)
            .setParameter("id", id)
            .getSingleResult();

        if (other > 0)
            throw conflict("Report is already matched to another item.");

        f.reportId = c.id;

        return f;
    }

    EmailNotice notice(String key) {
        return em.createQuery(
                "from EmailNotice where dedupeKey=:k",
                EmailNotice.class)
            .setParameter("k", key)
            .getResultStream()
            .findFirst()
            .orElse(null);
    }

    EmailNotice queue(
            String key,
            Long student,
            Long found,
            Long report,
            String type) {

        EmailNotice n = notice(key);

        if (n == null) {
            n = new EmailNotice();
            n.studentId = student;
            n.foundItemId = found;
            n.reportId = report;
            n.notificationType = type;
            n.deliveryStatus = "QUEUED";
            n.dedupeKey = key;
            n.createdAt = LocalDateTime.now();
            em.persist(n);

        } else if (n.deliveryStatus.equals("FAILED")) {
            n.deliveryStatus = "QUEUED";
            n.error = null;
        }

        return n;
    }

    void queueEventNotifications(CampusEvent event, String type) {
        for (Account account : students()) {
            EmailNotice n = queue(
                    "EVENT:" + event.id + ":" + event.notificationVersion + ":" + account.id,
                    account.id,
                    null,
                    null,
                    type);
            n.eventId = event.id;
            n.eventTitle = event.title;
            n.eventDate = event.eventDate;
        }
    }

    @PostMapping({
            "/found-items/{id}/alert",
            "/found-items/{id}/notify"
    })
    public Object alert(@PathVariable Long id) {

        FoundItem f = lock(FoundItem.class, id);

        if (f.reportId == null)
            throw bad("Confirm a match first.");

        Report c = lock(Report.class, f.reportId);

        if (!c.status.equals("OPEN")
                || !c.expiresAt.isAfter(LocalDateTime.now()))
            throw conflict("Report is not active.");

        queue("MATCH:" + c.id, c.studentId, id, c.id, "MATCH");

        return map(
                "message",
                "Notification queued. Report is solved only after successful email delivery.");
    }

    @PostMapping("/found-items/{id}/notify-all")
    public Object broadcast(@PathVariable Long id) {

        FoundItem f = lock(FoundItem.class, id);

        if (!f.status.equals("UNCLAIMED") || f.reportId != null)
            throw conflict("Only unmatched, unclaimed items can be broadcast.");

        if (active().stream().anyMatch(report ->
                Matching.compare(report, f).score() >= 25))
            throw bad("Review suggested matches before sending a general alert.");

        var people = students();

        if (people.isEmpty())
            throw bad("No students are registered.");

        for (Account a : people)
            queue("BROADCAST:" + id + ":" + a.id,
                    a.id, id, null, "BROADCAST");

        return map(
                "message",
                "Notifications queued for " + people.size()
                        + " students; existing deliveries are not repeated.");
    }

    @GetMapping("/found-items/{id}/notifications")
    public Object notices(@PathVariable Long id) {

        get(FoundItem.class, id);

        return em.createQuery(
                "from EmailNotice where foundItemId=:id order by createdAt desc",
                EmailNotice.class)
            .setParameter("id", id)
            .getResultList()
            .stream()
            .map(n -> map(
                    "id", n.id,
                    "student", person(get(Account.class, n.studentId), true),
                    "type", n.notificationType,
                    "status", n.deliveryStatus,
                    "sentAt", n.sentAt,
                    "error", n.error))
            .toList();
    }

    @GetMapping("/admin/dashboard/stats")
    public Object stats() {
        return map(
                "students", students().size(),
                "active", active().size(),
                "found", count("FoundItem"),
                "solved", reports("SOLVED").size(),
                "expired", count("ExpiredReport"));
    }

    long count(String entity) {
        return em.createQuery(
                "select count(x) from " + entity + " x",
                Long.class).getSingleResult();
    }

    Map<String, Object> event(CampusEvent e) {
        return map(
                "id", e.id,
                "title", e.title,
                "eventDate", e.eventDate,
                "createdAt", e.createdAt);
    }

    @GetMapping({"/events", "/events/upcoming"})
    public Object events() {
        return em.createQuery(
                "from CampusEvent where eventDate>=:d order by eventDate",
                CampusEvent.class)
            .setParameter("d", LocalDate.now())
            .getResultList()
            .stream()
            .map(this::event)
            .toList();
    }

    @GetMapping("/events/{id}")
    public Object eventOne(@PathVariable Long id) {
        return event(get(CampusEvent.class, id));
    }

    String store(MultipartFile pdf) throws IOException {

        if (pdf == null || pdf.isEmpty()
                || pdf.getSize() > 10 * 1024 * 1024
                || !"application/pdf".equalsIgnoreCase(pdf.getContentType()))
            throw bad("Select a PDF file under 10 MB.");

        byte[] data = pdf.getBytes();

        if (data.length < 5
                || !new String(data, 0, 5,
                        java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF-"))
            throw bad("Invalid PDF content.");

        Files.createDirectories(uploads);

        String name = UUID.randomUUID() + ".pdf";

        Files.write(
                uploads.resolve(name),
                data,
                StandardOpenOption.CREATE_NEW);

        return name;
    }

    LocalDate eventDate(String d) {
        try {
            LocalDate day = LocalDate.parse(d);

            if (day.isBefore(LocalDate.now()))
                throw bad("Event date cannot be in the past.");

            return day;

        } catch (java.time.format.DateTimeParseException e) {
            throw bad("Enter a valid event date.");
        }
    }

    void afterCommitDelete(String name) {
        org.springframework.transaction.support.TransactionSynchronizationManager
            .registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    public void afterCommit() {
                        try {
                            Files.deleteIfExists(uploads.resolve(name));
                        } catch (IOException e) {
                            org.slf4j.LoggerFactory
                                .getLogger(CampusApi.class)
                                .warn("Could not delete event PDF {}", name, e);
                        }
                    }
                });
    }

    void rollbackDelete(String name) {
        org.springframework.transaction.support.TransactionSynchronizationManager
            .registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    public void afterCompletion(int status) {
                        if (status != STATUS_COMMITTED) {
                            try {
                                Files.deleteIfExists(uploads.resolve(name));
                            } catch (IOException e) {
                                org.slf4j.LoggerFactory
                                    .getLogger(CampusApi.class)
                                    .warn("Could not remove uncommitted PDF", e);
                            }
                        }
                    }
                });
    }

    @PostMapping("/events")
    @ResponseStatus(HttpStatus.CREATED)
    public Object createEvent(
            @AuthenticationPrincipal SecurityConfig.Identity i,
            @RequestParam String title,
            @RequestParam String eventDate,
            @RequestParam MultipartFile pdf) throws IOException {

        admin(i);

        CampusEvent e = new CampusEvent();
        e.title = field(Map.of("title", title), "title", 150);
        e.eventDate = eventDate(eventDate);
        e.pdfStorageName = store(pdf);
        e.notificationVersion = 1;

        rollbackDelete(e.pdfStorageName);

        e.createdAt = LocalDateTime.now();

        em.persist(e);
        em.flush();

        queueEventNotifications(e, "EVENT_CREATED");

        return event(e);
    }

    @PutMapping("/events/{id}")
    public Object updateEvent(
            @AuthenticationPrincipal SecurityConfig.Identity i,
            @PathVariable Long id,
            @RequestParam String title,
            @RequestParam String eventDate,
            @RequestParam(required = false) MultipartFile pdf) throws IOException {

        admin(i);

        CampusEvent e = lock(CampusEvent.class, id);
        String updatedTitle = field(Map.of("title", title), "title", 150);
        LocalDate updatedDate = eventDate(eventDate);
        boolean changed = !e.title.equals(updatedTitle)
                || !e.eventDate.equals(updatedDate)
                || (pdf != null && !pdf.isEmpty());

        e.title = updatedTitle;
        e.eventDate = updatedDate;

        if (pdf != null && !pdf.isEmpty()) {
            String old = e.pdfStorageName;
            e.pdfStorageName = store(pdf);
            rollbackDelete(e.pdfStorageName);
            afterCommitDelete(old);
        }

        if (changed) {
            e.notificationVersion++;
            queueEventNotifications(e, "EVENT_UPDATED");
        }

        return event(e);
    }

    @DeleteMapping("/events/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteEvent(
            @AuthenticationPrincipal SecurityConfig.Identity i,
            @PathVariable Long id) {

        admin(i);

        CampusEvent e = lock(CampusEvent.class, id);

        afterCommitDelete(e.pdfStorageName);
        em.remove(e);
    }

    @GetMapping("/events/{id}/pdf")
    public ResponseEntity<Resource> download(@PathVariable Long id) {

        CampusEvent e = get(CampusEvent.class, id);

        Path file = uploads.resolve(e.pdfStorageName).normalize();

        if (!file.startsWith(uploads) || !Files.isRegularFile(file))
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Event document is missing.");

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=event-" + id + ".pdf")
                .body(new FileSystemResource(file));
    }
}