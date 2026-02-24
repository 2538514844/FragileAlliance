package com.dove.fragilealliance;

import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LanguageManager {

    private static final double ZH_ENGLISH_RATIO_THRESHOLD = 0.85;
    private static final int ZH_ENGLISH_RATIO_MIN_KEYS = 20;
    private static final Pattern LEGACY_ALIAS_KEY_LINE = Pattern.compile("(?m)^(enabled|day|dusk|night)\\s*:\\s*\".*\"\\s*(?:\\R|$)");

    private final JavaPlugin plugin;
    private final Map<String, String> messages = new HashMap<>();
    private String currentLang = "en";

    public LanguageManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.currentLang = plugin.getConfig().getString("language", "en");
        if (!"zh".equals(currentLang) && !"en".equals(currentLang)) {
            currentLang = "en";
        }
        loadLanguage(currentLang);
    }

    public void setLanguage(String lang) {
        if (!"zh".equals(lang) && !"en".equals(lang)) {
            lang = "en";
        }
        this.currentLang = lang;
        loadLanguage(lang);
        plugin.getConfig().set("language", lang);
        plugin.saveConfig();
    }

    public String getCurrentLang() {
        return currentLang;
    }

    public void reload() {
        loadLanguage(currentLang);
    }

    private void loadLanguage(String lang) {
        messages.clear();
        File langFile = new File(plugin.getDataFolder(), "lang_" + lang + ".lang");

        ensureLanguageFileExists(lang, langFile);

        YamlConfiguration bundledLang = loadBundledYaml(lang);
        YamlConfiguration bundledEn = loadBundledYaml("en");

        boolean rebuiltFromBundled = false;
        boolean zhDetectedAsEnglish = false;
        double zhEnglishRatio = 0.0;
        String backupFileName = null;
        int cleanedLegacyKeys = 0;

        LegacyCleanupResult cleanupResult = cleanupLegacyAliasKeys(langFile);
        if (cleanupResult.removedCount > 0) {
            cleanedLegacyKeys = cleanupResult.removedCount;
            if (cleanupResult.backupFileName != null) {
                backupFileName = cleanupResult.backupFileName;
            }
        }

        YamlConfiguration working = loadYamlStrict(langFile);

        if (working == null) {
            if (backupFileName == null) {
                backupFileName = backupLanguageFile(langFile);
            }
            if (rebuildLanguageFile(lang, langFile)) {
                rebuiltFromBundled = true;
                working = loadYamlStrict(langFile);
            }
        }

        if ("zh".equals(lang) && working != null && bundledEn != null) {
            Similarity similarity = calculateSimilarity(working, bundledEn);
            zhEnglishRatio = similarity.ratio;
            if (similarity.compared >= ZH_ENGLISH_RATIO_MIN_KEYS
                    && similarity.ratio >= ZH_ENGLISH_RATIO_THRESHOLD) {
                zhDetectedAsEnglish = true;
                String backup = backupLanguageFile(langFile);
                if (backup != null && backupFileName == null) {
                    backupFileName = backup;
                }
                if (rebuildLanguageFile(lang, langFile)) {
                    rebuiltFromBundled = true;
                    working = loadYamlStrict(langFile);
                }
            }
        }

        if (working == null) {
            working = new YamlConfiguration();
        }

        int autoFilled = 0;
        if (bundledLang != null) {
            autoFilled = fillMissingKeys(working, bundledLang);
            if (autoFilled > 0) {
                if (backupFileName == null) {
                    backupFileName = backupLanguageFile(langFile);
                }
                saveYaml(working, langFile);
            }
        }

        loadNestedKeys(working, "");

        if (bundledLang != null) {
            addMissingMessagesFrom(bundledLang);
        }
        if (bundledEn != null) {
            addMissingMessagesFrom(bundledEn);
        }

        if (backupFileName != null) {
            plugin.getLogger().info(get("log.lang.backup-created", backupFileName));
        }
        if (zhDetectedAsEnglish) {
            plugin.getLogger().warning(
                    get("log.lang.zh-detected-as-english", String.format("%.1f", zhEnglishRatio * 100.0)));
        }
        if (rebuiltFromBundled) {
            plugin.getLogger().warning(get("log.lang.rebuilt-from-bundled", langFile.getName(), lang));
        }
        if (autoFilled > 0) {
            plugin.getLogger().info(get("log.lang.keys-auto-filled", autoFilled, langFile.getName()));
        }
        if (cleanedLegacyKeys > 0) {
            plugin.getLogger().info(get("log.lang.legacy-keys-cleaned", cleanedLegacyKeys, langFile.getName()));
        }

        plugin.getLogger().info("Loaded language file: lang_" + lang + ".lang, " + messages.size() + " entries");
    }

    private void ensureLanguageFileExists(String lang, File langFile) {
        if (langFile.exists()) {
            return;
        }
        if (!rebuildLanguageFile(lang, langFile)) {
            writeMinimalLanguageFile(langFile, lang);
        }
    }

    private boolean rebuildLanguageFile(String lang, File langFile) {
        if (copyBundledLanguage(lang, langFile)) {
            return true;
        }
        if (!"en".equals(lang)) {
            plugin.getLogger().warning("Bundled lang_" + lang + ".lang not found. Keeping runtime fallback to en only.");
            return false;
        }
        return writeMinimalLanguageFile(langFile, lang);
    }

    private boolean copyBundledLanguage(String lang, File langFile) {
        String resourceName = "lang_" + lang + ".lang";
        try (InputStream stream = plugin.getResource(resourceName)) {
            if (stream == null) {
                return false;
            }
            File parent = langFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            Files.copy(stream, langFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to copy bundled language file " + resourceName + ": " + e.getMessage());
            return false;
        }
    }

    private boolean writeMinimalLanguageFile(File langFile, String lang) {
        String content;
        if ("zh".equals(lang)) {
            content = "loaded: \"脆弱同盟插件已加载！\"\n"
                    + "disabled: \"脆弱同盟插件已卸载。\"\n"
                    + "command.reloadlang.success: \"&a语言文件已重载并修复！\"\n";
        } else {
            content = "loaded: \"Fragile Alliance Plugin Loaded!\"\n"
                    + "disabled: \"Fragile Alliance Plugin Disabled.\"\n"
                    + "command.reloadlang.success: \"&aLanguage file reloaded!\"\n";
        }
        try {
            File parent = langFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            Files.writeString(langFile.toPath(), content, StandardCharsets.UTF_8);
            plugin.getLogger().warning("Created minimal fallback language file: " + langFile.getName());
            return true;
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to create fallback language file " + langFile.getName() + ": " + e.getMessage());
            return false;
        }
    }

    private String backupLanguageFile(File langFile) {
        if (langFile == null || !langFile.exists()) {
            return null;
        }
        String timestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").format(LocalDateTime.now());
        File backup = new File(langFile.getParentFile(), langFile.getName() + ".bak." + timestamp);
        try {
            Files.copy(langFile.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return backup.getName();
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to backup language file " + langFile.getName() + ": " + e.getMessage());
            return null;
        }
    }

    private YamlConfiguration loadYamlStrict(File file) {
        if (file == null || !file.exists()) {
            return null;
        }
        try {
            String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(content);
            return yaml;
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to parse language file " + file.getName() + ": " + e.getMessage());
            return null;
        }
    }

    private LegacyCleanupResult cleanupLegacyAliasKeys(File langFile) {
        if (langFile == null || !langFile.exists()) {
            return LegacyCleanupResult.NONE;
        }
        try {
            String original = Files.readString(langFile.toPath(), StandardCharsets.UTF_8);
            Matcher matcher = LEGACY_ALIAS_KEY_LINE.matcher(original);
            int removed = 0;
            StringBuffer sanitized = new StringBuffer();
            while (matcher.find()) {
                removed++;
                matcher.appendReplacement(sanitized, "");
            }
            matcher.appendTail(sanitized);
            if (removed <= 0) {
                return LegacyCleanupResult.NONE;
            }

            String backupFile = backupLanguageFile(langFile);
            Files.writeString(langFile.toPath(), sanitized.toString(), StandardCharsets.UTF_8);
            return new LegacyCleanupResult(removed, backupFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to cleanup legacy language keys in " + langFile.getName() + ": " + e.getMessage());
            return LegacyCleanupResult.NONE;
        }
    }

    private YamlConfiguration loadBundledYaml(String lang) {
        String resourceName = "lang_" + lang + ".lang";
        try (InputStream stream = plugin.getResource(resourceName)) {
            if (stream == null) {
                return null;
            }
            String content = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(content);
            return yaml;
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to parse bundled language file " + resourceName + ": " + e.getMessage());
            return null;
        }
    }

    private int fillMissingKeys(YamlConfiguration target, YamlConfiguration defaults) {
        Set<String> keys = new HashSet<>();
        collectLeafKeys(defaults, "", keys);
        int added = 0;
        for (String key : keys) {
            if (!target.contains(key) || target.getString(key) == null) {
                String value = defaults.getString(key);
                if (value != null) {
                    target.set(key, value);
                    added++;
                }
            }
        }
        return added;
    }

    private void addMissingMessagesFrom(YamlConfiguration source) {
        Set<String> keys = new HashSet<>();
        collectLeafKeys(source, "", keys);
        for (String key : keys) {
            if (messages.containsKey(key)) {
                continue;
            }
            String value = source.getString(key);
            if (value != null) {
                messages.put(key, ChatColor.translateAlternateColorCodes('&', value));
            }
        }
    }

    private void saveYaml(YamlConfiguration yaml, File file) {
        try {
            String content = yaml.saveToString();
            Files.writeString(file.toPath(), content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save language file " + file.getName() + ": " + e.getMessage());
        }
    }

    private Similarity calculateSimilarity(YamlConfiguration a, YamlConfiguration b) {
        Set<String> keys = new HashSet<>();
        collectLeafKeys(a, "", keys);

        int compared = 0;
        int same = 0;

        for (String key : keys) {
            String va = a.getString(key);
            String vb = b.getString(key);
            if (va == null || vb == null) {
                continue;
            }
            String na = normalizeForCompare(va);
            String nb = normalizeForCompare(vb);
            if (na.isEmpty() || nb.isEmpty()) {
                continue;
            }
            compared++;
            if (na.equalsIgnoreCase(nb)) {
                same++;
            }
        }

        return new Similarity(compared, same);
    }

    private String normalizeForCompare(String input) {
        return input
                .replaceAll("(?i)[&搂][0-9A-FK-OR]", "")
                .replace("\r", "")
                .replace("\n", "")
                .trim();
    }

    private void collectLeafKeys(ConfigurationSection config, String prefix, Set<String> keys) {
        if (config == null) {
            return;
        }
        for (String key : config.getKeys(false)) {
            String fullKey = prefix.isEmpty() ? key : prefix + "." + key;
            if (config.isConfigurationSection(key)) {
                collectLeafKeys(config.getConfigurationSection(key), fullKey, keys);
            } else {
                keys.add(fullKey);
            }
        }
    }

    private void loadNestedKeys(ConfigurationSection config, String prefix) {
        if (config == null) {
            return;
        }
        for (String key : config.getKeys(false)) {
            String fullKey = prefix.isEmpty() ? key : prefix + "." + key;
            if (config.isConfigurationSection(key)) {
                loadNestedKeys(config.getConfigurationSection(key), fullKey);
            } else {
                String value = config.getString(key);
                if (value != null) {
                    messages.put(fullKey, ChatColor.translateAlternateColorCodes('&', value));
                }
            }
        }
    }

    public String get(String key) {
        return messages.getOrDefault(key, "搂cMissing translation: " + key);
    }

    public String get(String key, Object... args) {
        String msg = get(key);
        return String.format(msg, args);
    }

    private static class Similarity {
        final int compared;
        final int same;
        final double ratio;

        Similarity(int compared, int same) {
            this.compared = compared;
            this.same = same;
            this.ratio = compared <= 0 ? 0.0 : ((double) same / (double) compared);
        }
    }

    private static class LegacyCleanupResult {
        static final LegacyCleanupResult NONE = new LegacyCleanupResult(0, null);

        final int removedCount;
        final String backupFileName;

        LegacyCleanupResult(int removedCount, String backupFileName) {
            this.removedCount = removedCount;
            this.backupFileName = backupFileName;
        }
    }
}

