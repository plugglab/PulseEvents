package com.voidpulse.pulseevents.commands;

import com.voidpulse.pulseevents.PulseEvents;
import com.voidpulse.pulseevents.events.PulseEvent;
import org.bukkit.command.CommandSender;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * /pe force <event> picks one specific event, then /pe force confirm starts it.
 * Skips chance, per-event cooldowns, votes, pause and world rules.
 */
public class ForceSubCommand extends BaseSubCommand {

    private record Pending(String eventInput, long expiresAtMillis) {
    }

    private final Map<String, Pending> pending = new HashMap<>();

    public ForceSubCommand(PulseEvents plugin) {
        super(plugin);
    }

    @Override
    public String getName() {
        return "force";
    }

    @Override
    public String getPermission() {
        return "pulseevents.admin";
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(lang.getWithPrefix("command.force.usage"));
            return;
        }

        String senderKey = sender.getName().toLowerCase(Locale.ROOT);
        String first = args[0].toLowerCase(Locale.ROOT);

        if ("cancel".equals(first)) {
            sender.sendMessage(lang.getWithPrefix(pending.remove(senderKey) != null
                    ? "command.force.cancelled"
                    : "command.force.nothing-pending"));
            return;
        }

        if ("confirm".equals(first)) {
            confirm(sender, senderKey);
            return;
        }

        String input = String.join(" ", args);
        PulseEvent event = eventManager.findEvent(input);
        if (event == null) {
            sender.sendMessage(lang.getWithPrefix("command.force.invalid-event", "%event%", input));
            return;
        }

        int seconds = Math.max(1, plugin.getConfig().getInt("force.confirm-seconds", 15));
        pending.put(senderKey, new Pending(input, System.currentTimeMillis() + seconds * 1000L));
        sender.sendMessage(lang.getWithPrefix(
                "command.force.confirm-prompt",
                "%event%", eventManager.getDisplayName(event),
                "%time%", String.valueOf(seconds)
        ));
        if (eventManager.isEventRunning()) {
            sender.sendMessage(lang.getWithPrefix(
                    "command.force.running-warning",
                    "%event%", eventManager.getCurrentEventDisplayName()
            ));
        }
    }

    private void confirm(CommandSender sender, String senderKey) {
        Pending request = pending.remove(senderKey);
        if (request == null) {
            sender.sendMessage(lang.getWithPrefix("command.force.nothing-pending"));
            return;
        }

        if (request.expiresAtMillis() < System.currentTimeMillis()) {
            sender.sendMessage(lang.getWithPrefix("command.force.expired"));
            return;
        }

        if (!enforceCommandCooldown(sender)) {
            return;
        }

        if (!eventManager.isEventsSystemEnabled()) {
            sender.sendMessage(lang.getWithPrefix("command.system-disabled"));
            return;
        }

        PulseEvent event = eventManager.findEvent(request.eventInput());
        if (event == null) {
            sender.sendMessage(lang.getWithPrefix("command.force.invalid-event", "%event%", request.eventInput()));
            return;
        }

        String name = eventManager.getDisplayName(event);

        if (eventManager.isEventRunning()) {
            pending.put(senderKey, request);
            sender.sendMessage(lang.getWithPrefix(
                    "command.force.running-warning",
                    "%event%", eventManager.getCurrentEventDisplayName()
            ));
            return;
        }

        if (eventManager.forceStartEvent(event)) {
            triggerCommandCooldown(sender);
            sender.sendMessage(lang.getWithPrefix("command.force.started", "%event%", name));
        } else {
            sender.sendMessage(lang.getWithPrefix("command.force.failed", "%event%", name));
        }
    }
}
