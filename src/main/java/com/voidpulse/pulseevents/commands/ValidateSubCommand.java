package com.voidpulse.pulseevents.commands;

import com.voidpulse.pulseevents.PulseEvents;
import org.bukkit.command.CommandSender;

import java.util.List;

public class ValidateSubCommand extends BaseSubCommand {

    public ValidateSubCommand(PulseEvents plugin) {
        super(plugin);
    }

    @Override
    public String getName() {
        return "validate";
    }

    @Override
    public String getPermission() {
        return "pulseevents.admin";
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (args.length > 0 && "dryrun".equalsIgnoreCase(args[0])) {
            String onlyFile = args.length > 1 ? args[1] : null;
            sender.sendMessage(lang.getWithPrefix("command.validate.dryrun-header"));
            for (String line : plugin.getCustomEventManager().dryRunCustomEvents(onlyFile)) {
                sender.sendMessage(line);
            }
            return;
        }

        if (args.length > 0 && "config".equalsIgnoreCase(args[0])) {
            List<String> configProblems = plugin.validateConfig();
            sender.sendMessage(lang.getWithPrefix("command.validate.config-header"));
            if (configProblems.isEmpty()) {
                sender.sendMessage(lang.getWithPrefix("command.validate.clean"));
            }
            for (String problem : configProblems) {
                sender.sendMessage(lang.get("command.validate.line", "%message%", problem));
            }
            return;
        }

        List<String> problems = plugin.getCustomEventManager().validateCustomEvents();

        sender.sendMessage(lang.getWithPrefix("command.validate.header"));
        if (problems.isEmpty()) {
            sender.sendMessage(lang.getWithPrefix("command.validate.clean"));
            return;
        }

        for (String problem : problems) {
            sender.sendMessage(lang.get("command.validate.line", "%message%", problem));
        }
    }
}
