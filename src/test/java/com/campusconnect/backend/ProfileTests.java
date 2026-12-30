package com.campusconnect.backend;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @IsolatedDatabase
class ProfileTests {
    @Autowired MockMvc mvc;
    @Autowired Users users;
    @Autowired Logins logins;
    @Autowired Images images;
    @Autowired Items items;
    private final User owner = new User();
    private static final String PHOTO = "https://lh3.googleusercontent.com/a/profile";

    @BeforeEach void create() {
        owner.name = "Student"; owner.email = UUID.randomUUID() + "@test.local";
        owner.role = Role.HOSTELLER; owner.googlePhoto = PHOTO;
        users.save(owner);
    }
    private String session() {
        String key = UUID.randomUUID().toString();
        Login login = new Login(); login.user = owner; login.access = AccountController.hash(key);
        login.accessExpiry = login.refreshExpiry = Instant.now().plusSeconds(600);
        logins.save(login);
        return "Bearer " + key;
    }
    @Test void detailsAreRequiredAcrossSessionsAndPrivateOnListings() throws Exception {
        owner.college = "Central College"; owner.branch = "Design"; owner.studyYear = 2;
        users.save(owner);
        String token = session();
        mvc.perform(get("/api/me").header("Authorization", token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.profileComplete").value(false));
        String body = """
            {"name":" Priya Rao ","college":"Central College","course":"B.Tech","branch":"Design","admissionYear":2023,"phone":"+919876543210"}
            """;
        for (String invalid : new String[]{body.replace("Design"," "), body.replace("B.Tech"," "),
                body.replace("2023","2"), body.replace("2023","9999"), body.replace("9876543210","a")})
            mvc.perform(put("/api/me").header("Authorization", token).contentType("application/json").content(invalid))
                .andExpect(status().isBadRequest());
        assertEquals("Student", users.findById(owner.id).orElseThrow().name);
        mvc.perform(put("/api/me").header("Authorization", token).contentType("application/json").content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.profileComplete").value(true));
        mvc.perform(get("/api/me").header("Authorization", session())).andExpect(jsonPath("$.name").value("Priya Rao"))
            .andExpect(jsonPath("$.profileComplete").value(true)).andExpect(jsonPath("$.admissionYear").value(2023))
            .andExpect(jsonPath("$.course").value("B.Tech")).andExpect(jsonPath("$.branch").value("Design"));
        assertEquals(2, users.findById(owner.id).orElseThrow().studyYear);
        Item item = new Item(); item.seller = owner; item.price = java.math.BigDecimal.ONE; item.title = "Notebook";
        items.save(item);
        mvc.perform(get("/api/items?mine=true").header("Authorization", token))
            .andExpect(jsonPath("$.rows[0].seller.avatar").value(PHOTO))
            .andExpect(jsonPath("$.rows[0].seller.college").doesNotExist())
            .andExpect(jsonPath("$.rows[0].seller.branch").doesNotExist())
            .andExpect(jsonPath("$.rows[0].seller.studyYear").doesNotExist())
            .andExpect(jsonPath("$.rows[0].seller.course").doesNotExist())
            .andExpect(jsonPath("$.rows[0].seller.admissionYear").doesNotExist())
            .andExpect(jsonPath("$.rows[0].seller.phone").doesNotExist())
            .andExpect(jsonPath("$.rows[0].seller.email").doesNotExist());
    }
    @Test void customPhotoWinsAndReplacedImagesAreRetired() throws Exception {
        String token = session();
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB), "jpeg", out);
        var photo = new MockMultipartFile("file", out.toByteArray());
        mvc.perform(multipart("/api/me/avatar").file(photo).header("Authorization", token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.hasCustomPhoto").value(true));
        String first = users.findById(owner.id).orElseThrow().avatarImage;
        byte[] bytes = mvc.perform(get("/api/images/" + first)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        var saved = ImageIO.read(new java.io.ByteArrayInputStream(bytes));
        assertEquals(384, saved.getWidth()); assertEquals(384, saved.getHeight());
        mvc.perform(multipart("/api/me/avatar").file("file", new byte[]{1, 2}).header("Authorization", token))
            .andExpect(status().isBadRequest());
        assertTrue(images.existsById(first));
        mvc.perform(multipart("/api/me/avatar").file(photo).header("Authorization", token)).andExpect(status().isOk());
        String second = users.findById(owner.id).orElseThrow().avatarImage;
        assertFalse(images.existsById(first)); assertTrue(images.existsById(second));
        mvc.perform(delete("/api/me/avatar").header("Authorization", token))
            .andExpect(jsonPath("$.hasCustomPhoto").value(false)).andExpect(jsonPath("$.avatar").value(PHOTO));
        assertFalse(images.existsById(second));
    }
}
