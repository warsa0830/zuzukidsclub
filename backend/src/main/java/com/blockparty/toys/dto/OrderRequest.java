package com.blockparty.toys.dto;

import java.util.List;

public record OrderRequest(String name, String email, String phone, String address,
                           String city, String state, String pincode, String paymentMethod, List<Item> items,
                           String house, String area, String landmark, String couponCode) {
    public record Item(long id, int qty, String color) {}
}
