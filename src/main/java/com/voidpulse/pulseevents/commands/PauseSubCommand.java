package com.voidpulse.pulseevents.commands;

import com.voidpulse.pulseevents.PulseEvents;
import com.voidpulse.pulseevents.manager.AnnouncementManager;
import org.bukkit.command.CommandSender;

public class PauseSubCommand extends BaseSubCommand {

    public PauseSubCommand(PulseEvents plugin) {
        super(plugin);
    }

    @Override
    public String getName() {
        return "pause";
    }

    @Override
    public String getPermission() {
        return "pulseevents.admin";
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        AnnouncementManager scheduler = plugin.getAnnouncementManager();

        if (!scheduler.pause()) {
            sender.sendMessage(lang.getWithPrefix("command.pause.already-paused"));
            return;
        }

        if (eventManager.isEventRunning()) {
            sender.sendMessage(lang.getWithPrefix(
                    "command.pause.paused-running",
                    "%event%",
                    eventManager.getCurrentEventDisplayName()
            ));
        } else {
            sender.sendMessage(lang.getWithPrefix("command.pause.paused"));
        }
    }
}
