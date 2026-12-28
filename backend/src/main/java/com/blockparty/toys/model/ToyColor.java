package com.blockparty.toys.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.util.Arrays;
import java.util.List;

/** One colour option of a toy (for example "Red"), with its own stock and its own photos. */
@Embeddable
public class ToyColor {
    @Column(name = "color_name", length = 40) public String name;
    @Column(name = "hex", length = 9) public String hex = "#cccccc";
    public int stock;
    /** Photo links of this colour, joined with a line break. Sent to the browser as the list "images". */
    @JsonIgnore @Column(name = "image_list", length = 2000) public String imageList = "";

    @JsonProperty("images")
    public List<String> getImages() {
        if (imageList == null || imageList.isBlank()) return List.of();
        return Arrays.stream(imageList.split("\n")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    @JsonProperty("images")
    public void setImages(List<String> l) {
        imageList = l == null ? "" : String.join("\n", l.stream().filter(s -> s != null && !s.isBlank()).map(String::trim).toList());
    }
}
