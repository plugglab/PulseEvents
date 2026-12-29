package com.voidpulse.pulseevents.manager;

import com.voidpulse.pulseevents.events.PulseEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Checks config.yml for values that would be ignored or break something at runtime.
 * Nothing here changes the config; it only reports what looks wrong.
 */
public class ConfigValidator {

    private static final Set<String> REWARD_MODES = Set.of("vault", "money", "command", "item", "custom-item", "customitem");
    private static final Set<String> RECOVERY_MODES = Set.of("wait-for-player", "reschedule");

    private final JavaPlugin plugin;
    private final EventManager eventManager;

    public ConfigValidator(JavaPlugin plugin, EventManager eventManager) {
        this.plugin = plugin;
        this.eventManager = eventManager;
    }

    public List<String> validate() {
        FileConfiguration config = plugin.getConfig();
        List<String> problems = new ArrayList<>();
        Set<String> eventKeys = knownEventKeys();

        String language = config.getString("settings.language", "en");
        if (!new File(plugin.getDataFolder(), "lang/" + language + ".yml").exists()) {
            problems.add("settings.language: no lang/" + language + ".yml file, falling back to en.");
        }

        checkNotNegative(config, "cooldown.event-start", problems);
        checkNotNegative(config, "cooldown.command", problems);

        int min = config.getInt("events.min-interval");
        int max = config.getInt("events.max-interval");
        if (min < 0) {
            problems.add("events.min-interval is negative (" + min + ").");
        }
        if (max < min) {
            problems.add("events.max-interval (" + max + ") is lower than events.min-interval (" + min + "); min-interval is used.");
        }
        if (max > 0 && max < 30) {
            problems.add("events.max-interval is under 30 seconds, events will run almost back to back.");
        }

        ConfigurationSection events = config.getConfigurationSection("events");
        if (events != null) {
            for (String key : events.getKeys(false)) {
                if (!events.isConfigurationSection(key)) {
                    continue;
                }
                String path = "events." + key + ".chance";
                if (config.contains(path)) {
                    int chance = config.getInt(path);
                    if (chance < 0 || chance > 100) {
                        problems.add(path + " is " + chance + ", use a value from 0 to 100.");
                    }
                }
                if (!eventKeys.contains(normalize(key))) {
                    problems.add("events." + key + ": no registered event has this key (see /pe events).");
                }
            }
        }

        checkRewards(config.getConfigurationSection("streak-rewards.milestones"), "streak-rewards.milestones", problems);

        if (config.getDouble("voting.cost", 0.0) < 0) {
            problems.add("voting.cost is negative.");
        }

        for (Integer minutes : config.getIntegerList("announcements.times")) {
            if (minutes == null || minutes <= 0) {
                problems.add("announcements.times has " + minutes + ", every entry must be a number of minutes above 0.");
            }
        }

        String color = config.getString("bossbar.color", "BLUE");
        if (!isEnum(BarColor.class, color)) {
            problems.add("bossbar.color '" + color + "' is not a boss bar color (e.g. BLUE, RED, PURPLE).");
        }
        String style = config.getString("bossbar.style", "SOLID");
        if (!isEnum(BarStyle.class, style)) {
            problems.add("bossbar.style '" + style + "' is not a boss bar style (e.g. SOLID, SEGMENTED_10).");
        }

        checkProgression(config, problems);

        int comboChance = config.getInt("combos.chance", 20);
        if (comboChance < 0 || comboChance > 100) {
            problems.add("combos.chance is " + comboChance + ", use a value from 0 to 100.");
        }
        checkEventList(config.getStringList("combos.exclude"), "combos.exclude", eventKeys, problems);

        ConfigurationSection cooldowns = config.getConfigurationSection("event-cooldowns");
        if (cooldowns != null) {
            for (String key : cooldowns.getKeys(false)) {
                if (cooldowns.getInt(key) < 0) {
                    problems.add("event-cooldowns." + key + " is negative.");
                }
                if (!"default".equals(key) && !eventKeys.contains(normalize(key))) {
                    problems.add("event-cooldowns." + key + ": no registered event has this key.");
                }
            }
        }

        if (config.getBoolean("multiworld.enabled", true)) {
            checkWorlds(config.getStringList("multiworld.allowed-worlds"), "multiworld.allowed-worlds", problems);
        }

        checkWorldSchedule(config, eventKeys, problems);

        String recovery = config.getString("recovery.when-empty", "wait-for-player");
        if (!RECOVERY_MODES.contains(recovery.toLowerCase(Locale.ROOT))) {
            problems.add("recovery.when-empty '" + recovery + "' is unknown, use wait-for-player or reschedule.");
        }
        checkNotNegative(config, "recovery.start-delay-seconds", problems);
        if (config.getInt("force.confirm-seconds", 15) < 1) {
            problems.add("force.confirm-seconds must be at least 1.");
        }

        return problems;
    }

    private void checkProgression(FileConfiguration config, List<String> problems) {
        ConfigurationSection pointRewards = config.getConfigurationSection("progression.points");
        if (pointRewards != null) {
            for (String key : pointRewards.getKeys(false)) {
                if (pointRewards.getInt(key) < 0) {
                    problems.add("progression.points." + key + " is negative.");
                }
            }
        }

        if (config.getBoolean("progression.multiplier.enabled", false)) {
            if (config.getDouble("progression.multiplier.value", 2.0) <= 0) {
                problems.add("progression.multiplier.value must be above 0.");
            }
            for (String day : config.getStringList("progression.multiplier.days")) {
                if (!isEnum(DayOfWeek.class, day)) {
                    problems.add("progression.multiplier.days has '" + day + "', use MONDAY ... SUNDAY.");
                }
            }
        }

        ConfigurationSection levels = config.getConfigurationSection("progression.levels");
        if (levels == null) {
            return;
        }

        int lastLevel = Integer.MIN_VALUE;
        int lastPoints = -1;
        List<Integer> sorted = new ArrayList<>();
        for (String key : levels.getKeys(false)) {
            try {
                sorted.add(Integer.parseInt(key));
            } catch (NumberFormatException exception) {
                problems.add("progression.levels." + key + ": level keys must be numbers.");
            }
        }
        sorted.sort(Integer::compareTo);

        for (int level : sorted) {
            int points = levels.getInt(level + ".points", -1);
            if (points < 0) {
                problems.add("progression.levels." + level + " is missing 'points'.");
                continue;
            }
            if (lastPoints >= 0 && points <= lastPoints) {
                problems.add("progression.levels." + level + " needs more points (" + points
                        + ") than level " + lastLevel + " (" + lastPoints + ").");
            }
            lastLevel = level;
            lastPoints = points;
        }

        for (String key : levels.getKeys(false)) {
            ConfigurationSection reward = levels.getConfigurationSection(key + ".reward");
            if (reward != null) {
                checkReward(reward, "progression.levels." + key + ".reward", problems);
            }
        }
    }

    private void checkRewards(ConfigurationSection section, String path, List<String> problems) {
        if (section == null) {
            return;
        }

        for (String key : section.getKeys(false)) {
            try {
                if (Integer.parseInt(key) <= 0) {
                    problems.add(path + "." + key + ": milestones must be above 0.");
                }
            } catch (NumberFormatException exception) {
                problems.add(path + "." + key + ": milestone keys must be numbers.");
            }

            ConfigurationSection reward = section.getConfigurationSection(key);
            if (reward != null) {
                checkReward(reward, path + "." + key, problems);
            }
        }
    }

    private void checkReward(ConfigurationSection reward, String path, List<String> problems) {
        String mode = reward.getString("mode", "").trim().toLowerCase(Locale.ROOT);
        if (mode.isEmpty()) {
            return;
        }
        if (!REWARD_MODES.contains(mode)) {
            problems.add(path + ".mode '" + mode + "' is unknown, use vault, command, item or custom-item.");
            return;
        }

        String value = reward.getString("value", "");
        switch (mode) {
            case "vault", "money" -> {
                if (reward.getDouble("value", -1) <= 0) {
                    problems.add(path + ".value must be an amount above 0 for vault rewards.");
                }
            }
            case "command" -> {
                if (value.isBlank()) {
                    problems.add(path + ".value needs a command.");
                }
            }
            case "item" -> {
                if (value.isBlank()) {
                    problems.add(path + ".value needs an item, e.g. \"DIAMOND 3\".");
                } else {
                    String material = value.trim().split("\\s+")[0];
                    if (!isEnum(Material.class, material)) {
                        problems.add(path + ".value uses unknown item '" + material + "'.");
                    }
                }
            }
            default -> {
            }
        }
    }

    private void checkWorldSchedule(FileConfiguration config, Set<String> eventKeys, List<String> problems) {
        if (!config.getBoolean("world-schedule.enabled", false)) {
            return;
        }

        ConfigurationSection def = config.getConfigurationSection("world-schedule.default");
        if (def != null) {
            checkEventList(def.getStringList("events"), "world-schedule.default.events", eventKeys, problems);
        }

        ConfigurationSection worlds = config.getConfigurationSection("world-schedule.worlds");
        if (worlds == null) {
            return;
        }

        for (String world : worlds.getKeys(false)) {
            if (Bukkit.getWorld(world) == null) {
                problems.add("world-schedule.worlds." + world + ": no loaded world with this name.");
            }
            checkEventList(worlds.getStringList(world + ".events"), "world-schedule.worlds." + world + ".events", eventKeys, problems);
        }

        boolean anyAuto = def == null || def.getBoolean("auto-events", true);
        for (String world : worlds.getKeys(false)) {
            anyAuto |= worlds.getBoolean(world + ".auto-events", true);
        }
        if (!anyAuto) {
            problems.add("world-schedule turns off auto-events everywhere, so no automatic event will ever start.");
        }
    }

    private void checkEventList(List<String> keys, String path, Set<String> eventKeys, List<String> problems) {
        for (String key : keys) {
            if (!eventKeys.contains(normalize(key))) {
                problems.add(path + " has '" + key + "', which is not a registered event.");
            }
        }
    }

    private void checkWorlds(List<String> worlds, String path, List<String> problems) {
        for (String world : worlds) {
            if (Bukkit.getWorld(world) == null) {
                problems.add(path + " has '" + world + "', which is not a loaded world.");
            }
        }
    }

    private void checkNotNegative(FileConfiguration config, String path, List<String> problems) {
        if (config.contains(path) && config.getInt(path) < 0) {
            problems.add(path + " is negative.");
        }
    }

    private Set<String> knownEventKeys() {
        Set<String> keys = new HashSet<>();
        for (PulseEvent event : eventManager.getRegisteredEvents()) {
            keys.add(normalize(event.getKey()));
        }
        // Coin Rain is skipped without Vault but its settings are still valid.
        keys.add(normalize("coin-rain"));
        return keys;
    }

    private static <E extends Enum<E>> boolean isEnum(Class<E> type, String value) {
        if (value == null) {
            return false;
        }
        try {
            Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static String normalize(String key) {
        return key.toLowerCase(Locale.ROOT).replaceAll("[\\s_-]+", "");
    }
}
