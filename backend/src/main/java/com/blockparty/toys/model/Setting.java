package com.blockparty.toys.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A store setting the admin can change (for example the extra discount percentage). */
@Entity
@Table(name = "settings")
public class Setting {
    @Id @Column(name = "setting_key") public String key;
    @Column(name = "setting_value") public String val;

    public Setting() {}

    public Setting(String key, String val) {
        this.key = key;
        this.val = val;
    }
}
