package com.voidpulse.pulseevents.commands;

import com.voidpulse.pulseevents.PulseEvents;
import com.voidpulse.pulseevents.manager.AnnouncementManager;
import org.bukkit.command.CommandSender;

public class ResumeSubCommand extends BaseSubCommand {

    public ResumeSubCommand(PulseEvents plugin) {
        super(plugin);
    }

    @Override
    public String getName() {
        return "resume";
    }

    @Override
    public String getPermission() {
        return "pulseevents.admin";
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        AnnouncementManager scheduler = plugin.getAnnouncementManager();

        if (!scheduler.resume()) {
            sender.sendMessage(lang.getWithPrefix("command.resume.not-paused"));
            return;
        }

        int next = scheduler.getSecondsUntilNextEvent();
        if (next > 0) {
            sender.sendMessage(lang.getWithPrefix("command.resume.resumed-next", "%time%", TimeFormat.seconds(next)));
        } else {
            sender.sendMessage(lang.getWithPrefix("command.resume.resumed"));
        }
    }
}
