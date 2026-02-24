package com.dove.fragilealliance;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class BlackMarketItem {
    private final int slot;
    private final Material material;
    private final String name;
    private final List<String> lore;
    private final String nameZh;
    private final String nameEn;
    private final List<String> loreZh;
    private final List<String> loreEn;
    private final int price;
    private final String effect;
    private final int amount;

    public BlackMarketItem(ConfigurationSection section) {
        this.slot = section.getInt("slot", -1);
        if (slot < 0 || slot > 53) {
            throw new IllegalArgumentException("Invalid slot: " + slot + " (must be 0-53)");
        }

        String materialName = section.getString("material");
        if (isBlank(materialName)) {
            throw new IllegalArgumentException("Missing material");
        }
        Material parsedMaterial = Material.matchMaterial(materialName);
        if (parsedMaterial == null) {
            throw new IllegalArgumentException("Invalid material: " + materialName);
        }
        this.material = parsedMaterial;

        this.name = section.getString("name");
        this.lore = section.getStringList("lore");
        this.nameZh = section.getString("name.zh");
        this.nameEn = section.getString("name.en");
        this.loreZh = section.getStringList("lore.zh");
        this.loreEn = section.getStringList("lore.en");
        if (isBlank(nameZh) && isBlank(nameEn) && isBlank(name)) {
            throw new IllegalArgumentException("Missing name fields (name.zh/name.en/name)");
        }

        this.price = section.getInt("price", 0);
        if (price < 0) {
            throw new IllegalArgumentException("Invalid price: " + price);
        }

        this.effect = section.getString("effect");
        if (isBlank(effect)) {
            throw new IllegalArgumentException("Missing effect");
        }

        this.amount = section.getInt("amount", 1);
        if (amount <= 0) {
            throw new IllegalArgumentException("Invalid amount: " + amount);
        }
    }

    public ItemStack createItem(String lang) {
        ItemStack item = new ItemStack(material, amount);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }

        String selectedName = selectName(lang);
        List<String> selectedLore = selectLore(lang);

        meta.setDisplayName(colorize(selectedName));
        meta.setLore(colorizeList(selectedLore));
        item.setItemMeta(meta);
        return item;
    }

    private String selectName(String lang) {
        boolean zh = "zh".equalsIgnoreCase(lang);
        if (zh) {
            if (notBlank(nameZh)) return nameZh;
            if (notBlank(nameEn)) return nameEn;
        } else {
            if (notBlank(nameEn)) return nameEn;
            if (notBlank(nameZh)) return nameZh;
        }
        return notBlank(name) ? name : "";
    }

    private List<String> selectLore(String lang) {
        boolean zh = "zh".equalsIgnoreCase(lang);
        if (zh) {
            if (!loreZh.isEmpty()) return loreZh;
            if (!loreEn.isEmpty()) return loreEn;
        } else {
            if (!loreEn.isEmpty()) return loreEn;
            if (!loreZh.isEmpty()) return loreZh;
        }
        return lore != null ? lore : Collections.emptyList();
    }

    private String colorize(String input) {
        return ChatColor.translateAlternateColorCodes('&', input == null ? "" : input);
    }

    private List<String> colorizeList(List<String> input) {
        if (input == null || input.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> colored = new ArrayList<>(input.size());
        for (String line : input) {
            colored.add(colorize(line));
        }
        return colored;
    }

    private boolean notBlank(String text) {
        return text != null && !text.trim().isEmpty();
    }

    private boolean isBlank(String text) {
        return !notBlank(text);
    }

    public int getSlot() {
        return slot;
    }

    public int getPrice() {
        return price;
    }

    public String getEffect() {
        return effect;
    }

    public int getAmount() {
        return amount;
    }
}

