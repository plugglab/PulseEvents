package com.voidpulse.pulseevents.commands;

import com.voidpulse.pulseevents.PulseEvents;
import com.voidpulse.pulseevents.manager.AnnouncementManager;
import org.bukkit.command.CommandSender;

public class StatusSubCommand extends BaseSubCommand {

    public StatusSubCommand(PulseEvents plugin) {
        super(plugin);
    }

    @Override
    public String getName() {
        return "status";
    }

    @Override
    public String getPermission() {
        return "pulseevents.admin";
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (!eventManager.isEventsSystemEnabled()) {
            sender.sendMessage(lang.getWithPrefix("command.system-disabled"));
            return;
        }

        AnnouncementManager scheduler = plugin.getAnnouncementManager();

        if (eventManager.isEventRunning()) {
            sender.sendMessage(lang.getWithPrefix(
                    "command.status.running",
                    "%event%",
                    eventManager.getCurrentEventDisplayName()
            ));
        } else {
            sender.sendMessage(lang.getWithPrefix("command.status.idle"));
        }

        if (scheduler.isPaused()) {
            sender.sendMessage(lang.getWithPrefix("command.status.paused"));
            return;
        }

        if (scheduler.isWaitingForPlayers()) {
            sender.sendMessage(lang.getWithPrefix("command.status.waiting-for-players"));
            return;
        }

        int next = scheduler.getSecondsUntilNextEvent();
        if (next > 0) {
            sender.sendMessage(lang.getWithPrefix("command.status.next", "%time%", TimeFormat.seconds(next)));
        } else if (eventManager.hasQueuedEvents()) {
            sender.sendMessage(lang.getWithPrefix("command.status.queue-waiting"));
        }
    }
}
