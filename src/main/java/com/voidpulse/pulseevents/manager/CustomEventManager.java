package com.voidpulse.pulseevents.manager;

import com.voidpulse.pulseevents.events.ConfiguredPulseEvent;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffectType;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class CustomEventManager {

    private final JavaPlugin plugin;
    private final LanguageManager lang;
    private final EconomyManager economyManager;
    private final WorldCheck worldCheck;

    public CustomEventManager(JavaPlugin plugin, LanguageManager lang, EconomyManager economyManager, WorldCheck worldCheck) {
        this.plugin = plugin;
        this.lang = lang;
        this.economyManager = economyManager;
        this.worldCheck = worldCheck;
    }

    public List<ConfiguredPulseEvent> loadCustomEvents() {
        List<ConfiguredPulseEvent> events = new ArrayList<>();
        File eventsFolder = new File(plugin.getDataFolder(), "events");
        ensureExampleEvents(eventsFolder);

        File[] eventFiles = eventsFolder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (eventFiles == null || eventFiles.length == 0) {
            return events;
        }

        for (File eventFile : eventFiles) {
            YamlConfiguration configuration = YamlConfiguration.loadConfiguration(eventFile);
            ConfigurationSection section = configuration.getConfigurationSection("event");
            if (section == null) {
                plugin.getLogger().warning("Custom event file '" + eventFile.getName() + "' is missing the top-level 'event' section.");
                continue;
            }

            String key = section.getString("key", stripExtension(eventFile.getName()));
            if (!section.getBoolean("enabled", true)) {
                continue;
            }

            List<String> problems = validateEventSection(key, section);
            if (!problems.isEmpty()) {
                for (String problem : problems) {
                    plugin.getLogger().warning(problem);
                }
                continue;
            }

            ConfiguredPulseEvent event = ConfiguredPulseEvent.fromConfig(
                    plugin,
                    lang,
                    economyManager,
                    worldCheck,
                    eventFile,
                    key,
                    section
            );

            if (event == null) {
                plugin.getLogger().warning("Custom event '" + key + "' was skipped because it has no valid actions.");
                continue;
            }

            events.add(event);
        }

        plugin.getLogger().info("Loaded " + events.size() + " custom PulseEvents event(s).");
        return events;
    }

    public List<String> validateCustomEvents() {
        List<String> problems = new ArrayList<>();
        File eventsFolder = new File(plugin.getDataFolder(), "events");
        File[] eventFiles = eventsFolder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (eventFiles == null) {
            return problems;
        }

        for (File eventFile : eventFiles) {
            YamlConfiguration configuration = YamlConfiguration.loadConfiguration(eventFile);
            ConfigurationSection section = configuration.getConfigurationSection("event");
            if (section == null) {
                problems.add(eventFile.getName() + ": missing top-level event section");
                continue;
            }

            String key = section.getString("key", stripExtension(eventFile.getName()));
            problems.addAll(validateEventSection(key, section));
        }

        return problems;
    }

    /**
     * Builds every custom event file the same way a reload would, without registering anything,
     * and describes what would happen to each one. Used by /pe validate dryrun.
     */
    public List<String> dryRunCustomEvents(String onlyFile) {
        List<String> lines = new ArrayList<>();
        File eventsFolder = new File(plugin.getDataFolder(), "events");
        File[] eventFiles = eventsFolder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (eventFiles == null || eventFiles.length == 0) {
            lines.add(lang.get("command.validate.dryrun-none"));
            return lines;
        }

        Arrays.sort(eventFiles, Comparator.comparing(File::getName));
        Map<String, String> keyOwners = new HashMap<>();
        int matched = 0;

        for (File eventFile : eventFiles) {
            YamlConfiguration configuration = YamlConfiguration.loadConfiguration(eventFile);
            ConfigurationSection section = configuration.getConfigurationSection("event");
            String fileName = eventFile.getName();
            String key = section == null ? stripExtension(fileName) : section.getString("key", stripExtension(fileName));

            String previousOwner = section == null || !section.getBoolean("enabled", true)
                    ? null
                    : keyOwners.putIfAbsent(key.toLowerCase(Locale.ROOT), fileName);

            if (onlyFile != null && !fileName.equalsIgnoreCase(onlyFile) && !stripExtension(fileName).equalsIgnoreCase(onlyFile)) {
                continue;
            }
            matched++;

            if (section == null) {
                lines.add(lang.get("command.validate.dryrun-skip", "%file%", fileName, "%reason%", "missing top-level 'event' section"));
                continue;
            }

            if (!section.getBoolean("enabled", true)) {
                lines.add(lang.get("command.validate.dryrun-disabled", "%file%", fileName));
                continue;
            }

            List<String> problems = validateEventSection(key, section);
            if (!problems.isEmpty()) {
                lines.add(lang.get("command.validate.dryrun-skip", "%file%", fileName, "%reason%", problems.size() + " problem(s)"));
                for (String problem : problems) {
                    lines.add(lang.get("command.validate.line", "%message%", "  " + problem));
                }
                continue;
            }

            ConfiguredPulseEvent event = ConfiguredPulseEvent.fromConfig(plugin, lang, economyManager, worldCheck, eventFile, key, section);
            if (event == null) {
                lines.add(lang.get("command.validate.dryrun-skip", "%file%", fileName, "%reason%", "no action could be built"));
                continue;
            }

            ConfigurationSection actions = section.getConfigurationSection("actions");
            int actionCount = actions == null ? 0 : actions.getKeys(false).size();
            List<String> worlds = event.getAllowedWorlds();

            lines.add(lang.get("command.validate.dryrun-ok", "%file%", fileName, "%event%", event.getName(), "%key%", event.getKey()));
            lines.add(lang.get(
                    "command.validate.dryrun-detail",
                    "%duration%", String.valueOf(event.getDuration()),
                    "%chance%", String.valueOf(event.getChance()),
                    "%players%", String.valueOf(event.getMinPlayers()),
                    "%actions%", String.valueOf(actionCount),
                    "%worlds%", worlds.isEmpty() ? "all" : String.join(", ", worlds),
                    "%vote%", event.isVoteEnabled() ? "yes" : "no"
            ));

            if (previousOwner != null) {
                lines.add(lang.get("command.validate.line", "%message%",
                        "  key '" + key + "' is also used by " + previousOwner + ", only one of them will work."));
            }
            if (event.getChance() == 0) {
                lines.add(lang.get("command.validate.line", "%message%",
                        "  chance is 0, so it only runs from the queue, /pe force or votes."));
            }
            if (event.getMinPlayers() > plugin.getServer().getMaxPlayers()) {
                lines.add(lang.get("command.validate.line", "%message%",
                        "  min-players is higher than the server's max players, it can never start."));
            }
            for (String world : worlds) {
                if (plugin.getServer().getWorld(world) == null) {
                    lines.add(lang.get("command.validate.line", "%message%", "  allowed world '" + world + "' is not loaded."));
                }
            }
        }

        if (onlyFile != null && matched == 0) {
            lines.add(lang.get("command.validate.dryrun-not-found", "%file%", onlyFile));
        }

        return lines;
    }

    public void saveEventChance(ConfiguredPulseEvent event) {
        File sourceFile = event.getSourceFile();
        YamlConfiguration configuration = YamlConfiguration.loadConfiguration(sourceFile);
        configuration.set("event.chance", event.getChance());

        try {
            configuration.save(sourceFile);
        } catch (IOException exception) {
            plugin.getLogger().warning("Failed to save chance for custom event '" + event.getKey() + "': " + exception.getMessage());
        }
    }

    private void ensureExampleEvents(File eventsFolder) {
        if (!eventsFolder.exists() && !eventsFolder.mkdirs()) {
            plugin.getLogger().warning("Could not create custom events folder at " + eventsFolder.getAbsolutePath());
            return;
        }

        saveExampleEvent("meteor-shower.yml");
        saveExampleEvent("gravity-well.yml");
        saveExampleEvent("hot-potato.yml");
    }

    private void saveExampleEvent(String fileName) {
        File targetFile = new File(new File(plugin.getDataFolder(), "events"), fileName);
        if (!targetFile.exists()) {
            plugin.saveResource("events/" + fileName, false);
        }
    }

    private String stripExtension(String fileName) {
        int lastDot = fileName.lastIndexOf('.');
        return lastDot >= 0 ? fileName.substring(0, lastDot) : fileName;
    }

    private List<String> validateEventSection(String key, ConfigurationSection section) {
        List<String> problems = new ArrayList<>();

        if (section.getInt("duration", 0) <= 0) {
            problems.add("Custom event '" + key + "' has invalid duration. Use a value greater than 0.");
        }

        String icon = section.getString("icon", "NETHER_STAR");
        try {
            Material.valueOf(icon.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            problems.add("Custom event '" + key + "' uses unknown icon material '" + icon + "'.");
        }

        ConfigurationSection actionsSection = section.getConfigurationSection("actions");
        if (actionsSection == null || actionsSection.getKeys(false).isEmpty()) {
            problems.add("Custom event '" + key + "' has no actions configured.");
            return problems;
        }

        for (String actionKey : actionsSection.getKeys(false)) {
            ConfigurationSection actionSection = actionsSection.getConfigurationSection(actionKey);
            if (actionSection == null) {
                problems.add("Custom event '" + key + "' action '" + actionKey + "' is missing a section.");
                continue;
            }

            validateAction(key, actionKey, actionSection, problems);
        }

        return problems;
    }

    private void validateAction(String eventKey, String actionKey, ConfigurationSection actionSection, List<String> problems) {
        String type = actionSection.getString("type", "").toLowerCase(Locale.ROOT);
        if (type.isBlank()) {
            problems.add("Custom event '" + eventKey + "' action '" + actionKey + "' is missing a type.");
            return;
        }

        switch (type) {
            case "message", "teleport", "strike-lightning", "velocity", "ignite" -> {
            }
            case "title" -> {
            }
            case "sound" -> {
                String sound = actionSection.getString("sound", "");
                try {
                    Sound.valueOf(sound.toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException exception) {
                    problems.add("Custom event '" + eventKey + "' action '" + actionKey + "' uses unknown sound '" + sound + "'.");
                }
            }
            case "potion" -> {
                String effect = actionSection.getString("effect", "");
                if (PotionEffectType.getByName(effect.toUpperCase(Locale.ROOT)) == null) {
                    problems.add("Custom event '" + eventKey + "' action '" + actionKey + "' uses unknown potion effect '" + effect + "'.");
                }
            }
            case "spawn-mob" -> {
                String entity = actionSection.getString("entity", "ZOMBIE");
                try {
                    EntityType.valueOf(entity.toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException exception) {
                    problems.add("Custom event '" + eventKey + "' action '" + actionKey + "' uses unknown entity '" + entity + "'.");
                }
            }
            case "spawn-tnt" -> {
            }
            case "console-command", "player-command" -> {
                if (actionSection.getString("command", "").isBlank()) {
                    problems.add("Custom event '" + eventKey + "' action '" + actionKey + "' requires a command.");
                }
            }
            case "economy-reward" -> {
                if (!economyManager.isAvailable()) {
                    problems.add("Custom event '" + eventKey + "' action '" + actionKey + "' requires Vault economy, but no provider is available.");
                }
            }
            default -> problems.add("Custom event '" + eventKey + "' action '" + actionKey + "' uses unsupported type '" + type + "'.");
        }
    }
}
