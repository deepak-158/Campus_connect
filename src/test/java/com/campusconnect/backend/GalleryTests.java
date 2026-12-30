package com.campusconnect.backend;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest @IsolatedDatabase
class GalleryTests {
    @Autowired Users users;
    @Autowired Items items;
    @Autowired Images images;
    @Autowired MediaController media;

    @Test void aFailedReplacementPreservesTheOldGallery() throws Exception {
        User u = new User(); u.email = UUID.randomUUID() + "@test.local"; u.role = Role.HOSTELLER;
        users.save(u);
        Item item = new Item(); item.seller = u; item.title = "Photo test"; items.save(item);
        var png = new MockMultipartFile("photo", Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII="));
        var invalid = new MockMultipartFile("extra", new byte[0]);
        media.gallery(item.id, png, List.of(png), () -> u.email);
        String cover = items.findById(item.id).orElseThrow().photo;
        var extra = media.extraPhotos(item.id);
        long before = images.count();
        assertThrows(ResponseStatusException.class,
            () -> media.gallery(item.id, png, List.of(png, invalid), () -> u.email));
        assertEquals(cover, items.findById(item.id).orElseThrow().photo);
        assertEquals(extra, media.extraPhotos(item.id));
        assertEquals(before, images.count());
        media.gallery(item.id, png, List.of(png), () -> u.email);
        assertFalse(images.existsById(cover));
        assertFalse(images.existsById(extra.getFirst()));
        assertEquals(before, images.count());
    }
}
