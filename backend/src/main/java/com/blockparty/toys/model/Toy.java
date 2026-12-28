package com.blockparty.toys.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "toys")
public class Toy {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String name;
    public String emoji = "🧸";
    @Column(name = "min_age") public int min;
    @Column(name = "max_age") public int max;
    /** Selling price charged to customers. */
    public int price;
    /** Original/list price (MRP); when greater than price, the difference is shown as a discount. */
    @Column(name = "mrp", columnDefinition = "integer default 0 not null") public int mrp;
    public String color = "#ffd6e0";
    public boolean trending;
    public String category;
    @Column(length = 2000) public String description;
    @ElementCollection(fetch = FetchType.EAGER) @CollectionTable(name = "toy_features") @OrderColumn
    @Column(name = "feature", length = 300) public List<String> features = new ArrayList<>();
    @ElementCollection(fetch = FetchType.EAGER) @CollectionTable(name = "toy_images") @OrderColumn
    @Column(name = "url", length = 1000) public List<String> images = new ArrayList<>();
    @Column(name = "gst_rate", columnDefinition = "integer default 5 not null") public int gstRate = 5; // GST % already included in the price (confirm the right rate with your accountant)
    /** What the toy costs the shop owner. Accepted from the admin form but never sent to browsers (see AdminExtrasController). */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Column(name = "cost_price", columnDefinition = "integer default 0 not null") public int costPrice;
    public int stock;
    /** Colour options. Empty = the toy has one look. When filled, each colour has its own stock and "stock" above is their total. */
    @ElementCollection(fetch = FetchType.EAGER) @CollectionTable(name = "toy_colors") @OrderColumn
    public List<ToyColor> colors = new ArrayList<>();
    @Column(name = "weight_grams", columnDefinition = "integer default 0 not null") public int weightGrams; // packed weight of one piece, used for courier rates (0 = use the shop default)
    public String sku; // barcode or shop code, used by counter billing
    public String subCategory;
    public String brand; // shown as a filter in the shop
    @Column(length = 1000) public String videoUrl; // product video: an uploaded file or a https:// link (YouTube links work)
    @Version @Column(columnDefinition = "bigint default 0 not null") public long version; // stops two sales from overselling the last item
    public boolean active = true;

    /** Finds a colour by name (ignoring capitals), or null. */
    public ToyColor colorNamed(String n) {
        if (n == null || colors == null) return null;
        for (ToyColor c : colors) if (c.name != null && c.name.equalsIgnoreCase(n.trim())) return c;
        return null;
    }

    /** Main photo, sent to the browser as "image". */
    public String getImage() { return images == null || images.isEmpty() ? null : images.get(0); }
}
