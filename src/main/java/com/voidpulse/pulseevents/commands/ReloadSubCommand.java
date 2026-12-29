package com.voidpulse.pulseevents.commands;

import com.voidpulse.pulseevents.PulseEvents;
import org.bukkit.command.CommandSender;

import java.util.List;

public class ReloadSubCommand extends BaseSubCommand {

    public ReloadSubCommand(PulseEvents plugin) {
        super(plugin);
    }

    @Override
    public String getName() {
        return "reload";
    }

    @Override
    public String getPermission() {
        return "pulseevents.admin";
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (!enforceCommandCooldown(sender)) {
            return;
        }

        plugin.reloadPlugin();
        triggerCommandCooldown(sender);
        sender.sendMessage(lang.getWithPrefix(
                "command.reload.success",
                "%language%",
                plugin.getConfig().getString("settings.language", "en")
        ));

        List<String> configProblems = plugin.validateConfig();
        List<String> eventProblems = plugin.getCustomEventManager().validateCustomEvents();
        if (configProblems.isEmpty() && eventProblems.isEmpty()) {
            sender.sendMessage(lang.getWithPrefix("command.reload.check-clean"));
            return;
        }

        sender.sendMessage(lang.getWithPrefix(
                "command.reload.check-problems",
                "%amount%",
                String.valueOf(configProblems.size() + eventProblems.size())
        ));
        for (String problem : configProblems) {
            sender.sendMessage(lang.get("command.validate.line", "%message%", "config.yml: " + problem));
        }
        for (String problem : eventProblems) {
            sender.sendMessage(lang.get("command.validate.line", "%message%", problem));
        }
    }
}
