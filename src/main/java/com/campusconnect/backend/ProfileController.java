package com.campusconnect.backend;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.*;
import java.security.Principal;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api/me")
class ProfileController {
    private final Users users;
    private final Admins admins;
    private final Images images;

    ProfileController(Users users, Admins admins, Images images) {
        this.users = users; this.admins = admins; this.images = images;
    }

    // Student and contact details are only returned to the profile owner.
    record Profile(Long id, String name, Role role, String email, String phone, boolean emailVerified,
                   boolean phoneVerified, boolean admin, String college, String course, String branch, Integer admissionYear,
                   boolean profileComplete, String avatar, boolean hasCustomPhoto, boolean hasGooglePhoto) {}

    private Profile profile(User u) {
        boolean admin = admins.is(u);
        return new Profile(u.id, u.name, u.role, u.email, Objects.toString(u.phone, ""), u.emailVerified,
            u.phoneVerified, admin, Objects.toString(u.college, ""), Objects.toString(u.course, ""),
            Objects.toString(u.branch, ""), u.admissionYear,
            admin || u.hasStudentDetails(), u.getAvatar(), u.avatarImage != null, u.googlePhoto != null);
    }

    @GetMapping Profile current(Principal p) {
        return profile(users.findByEmail(p.getName()).orElseThrow());
    }

    private static String text(String value, int max) {
        String result = Objects.toString(value, "").strip();
        if (result.isBlank() || result.length() > max || result.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException();
        return result;
    }

    @Transactional @PutMapping Profile update(@RequestBody Map<String, String> fields, Principal p) {
        User u = users.lockByEmail(p.getName()).orElseThrow();
        u.name = text(fields.get("name"), 100);
        if (!admins.is(u)) {
            u.college = text(fields.get("college"), 150);
            u.course = text(fields.get("course"), 100);
            u.branch = text(fields.get("branch"), 100);
            String year = text(fields.get("admissionYear"), 4);
            if (!year.matches("[0-9]{4}")) throw new IllegalArgumentException();
            u.admissionYear = Integer.valueOf(year);
            if (!User.validAdmissionYear(u.admissionYear)) throw new IllegalArgumentException();
        }
        if (fields.containsKey("phone")) {
            String phone = Objects.toString(fields.get("phone"), "").strip();
            if (!phone.isEmpty() && !phone.matches("\\+?[0-9]{10,15}")) throw new IllegalArgumentException();
            if (!phone.equals(u.phone)) {
                u.phone = phone; u.phoneVerified = false;
                if ("phone".equals(u.purpose)) u.purpose = null;
            }
        }
        return profile(u);
    }

    @PostMapping("/avatar") @Transactional
    Profile upload(@RequestParam MultipartFile file, Principal p) {
        Image avatar = thumbnail(file);
        User u = users.lockByEmail(p.getName()).orElseThrow();
        images.save(avatar);
        if (u.avatarImage != null) images.deleteById(u.avatarImage);
        u.avatarImage = avatar.id;
        return profile(u);
    }

    @DeleteMapping("/avatar") @Transactional
    Profile reset(Principal p) {
        User u = users.lockByEmail(p.getName()).orElseThrow();
        if (u.avatarImage != null) images.deleteById(u.avatarImage);
        u.avatarImage = null;
        return profile(u);
    }

    // Decode a bounded thumbnail and drop camera metadata before storing it.
    private static Image thumbnail(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > 2 * 1024 * 1024) throw new IllegalArgumentException();
        try (var bytes = file.getInputStream(); var input = new javax.imageio.stream.MemoryCacheImageInputStream(bytes)) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IllegalArgumentException();
            var reader = readers.next();
            try {
                boolean png = reader.getFormatName().equalsIgnoreCase("PNG");
                if (!png && !reader.getFormatName().equalsIgnoreCase("JPEG")) throw new IllegalArgumentException();
                reader.setInput(input, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || w > 12000 || h > 12000 || (long) w * h > 40000000)
                    throw new IllegalArgumentException();
                int side = Math.min(w, h), size = Math.min(side, 384);
                var options = reader.getDefaultReadParam();
                options.setSourceRegion(new java.awt.Rectangle((w - side) / 2, (h - side) / 2, side, side));
                int sample = Math.max(1, side / 768);
                options.setSourceSubsampling(sample, sample, 0, 0);
                var source = reader.read(0, options);
                var square = new BufferedImage(size, size, png ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
                var drawing = square.createGraphics();
                try {
                    drawing.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    drawing.drawImage(source, 0, 0, size, size, null);
                } finally { drawing.dispose(); }
                var output = new ByteArrayOutputStream();
                ImageIO.write(square, png ? "png" : "jpeg", output);
                Image result = new Image();
                result.id = UUID.randomUUID().toString();
                result.type = png ? "image/png" : "image/jpeg";
                result.data = output.toByteArray();
                return result;
            } finally { reader.dispose(); }
        } catch (IOException invalid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
    }
}
