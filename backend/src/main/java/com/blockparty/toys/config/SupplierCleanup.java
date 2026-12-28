package com.blockparty.toys.config;

import com.blockparty.toys.model.Setting;
import com.blockparty.toys.model.Toy;
import com.blockparty.toys.model.ToyColor;
import com.blockparty.toys.repository.BannerRepository;
import com.blockparty.toys.repository.SettingRepository;
import com.blockparty.toys.repository.ToyRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.ArrayList;
import java.util.List;

/** Runs once: removes the built-in Lumo products and banners from an existing database. Admin uploads are kept. */
@Component
@Order(4)
public class SupplierCleanup implements CommandLineRunner {
    private final ToyRepository toys;
    private final BannerRepository banners;
    private final SettingRepository settings;

    public SupplierCleanup(ToyRepository toys, BannerRepository banners, SettingRepository settings) {
        this.toys = toys;
        this.banners = banners;
        this.settings = settings;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (settings.existsById("cleanup.lumo.v1")) return;
        for (Toy t : toys.findAll()) {
            boolean changed = t.images.removeIf(u -> u.startsWith("/catalog/"));
            boolean colorPhotos = false;
            for (ToyColor c : t.colors) {
                List<String> keep = new ArrayList<>(c.getImages());
                if (keep.removeIf(u -> u.startsWith("/catalog/"))) { c.setImages(keep); changed = true; }
                colorPhotos |= !keep.isEmpty();
            }
            if (t.sku != null && t.sku.startsWith("LUMO-") && t.images.isEmpty() && !colorPhotos) toys.delete(t);
            else if (changed) toys.save(t);
        }
        banners.findAll().stream().filter(b -> b.mediaUrl != null && b.mediaUrl.startsWith("/banners/")).forEach(banners::delete);
        settings.save(new Setting("cleanup.lumo.v1", "1"));
    }
}
