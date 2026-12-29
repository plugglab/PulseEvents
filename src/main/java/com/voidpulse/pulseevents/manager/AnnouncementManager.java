package com.voidpulse.pulseevents.manager;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

public class AnnouncementManager {

    private final JavaPlugin plugin;
    private final EventManager eventManager;
    private final LanguageManager lang;
    private final Random random = new Random();
    private final List<BukkitTask> announcementTasks = new ArrayList<>();
    private BukkitTask nextRandomEventTask;
    private BukkitTask queueRetryTask;
    private long nextEventAtMillis;
    private boolean paused;
    private int pausedRemainingSeconds = -1;
    private boolean waitingForPlayers;

    public AnnouncementManager(JavaPlugin plugin, EventManager eventManager, LanguageManager lang) {
        this.plugin = plugin;
        this.eventManager = eventManager;
        this.lang = lang;
    }

    public void start() {
        refreshSchedules();
    }

    public void stop() {
        cancelAnnouncements();
        cancelNextRandomEventTask();
        cancelQueueRetryTask();
    }

    public void refreshSchedules() {
        stop();
        waitingForPlayers = false;

        if (paused || !eventManager.isEventsSystemEnabled() || eventManager.isEventRunning()) {
            return;
        }

        if (eventManager.hasQueuedEvents()) {
            if (!eventManager.tryStartNextQueuedEvent()) {
                scheduleQueueRetry();
            }
            return;
        }

        scheduleNextAutomaticEvent();
    }

    public void onEventStarted() {
        cancelAnnouncements();
        cancelNextRandomEventTask();
        cancelQueueRetryTask();
    }

    public void onEventStopped() {
        cancelQueueRetryTask();

        if (paused) {
            pausedRemainingSeconds = -1;
            return;
        }

        if (!eventManager.isEventsSystemEnabled()) {
            stop();
            return;
        }

        if (eventManager.hasQueuedEvents()) {
            if (!eventManager.tryStartNextQueuedEvent()) {
                scheduleQueueRetry();
            }
            return;
        }

        scheduleNextAutomaticEvent();
    }

    public void onQueueUpdated() {
        cancelAnnouncements();
        cancelNextRandomEventTask();

        if (paused || !eventManager.isEventsSystemEnabled() || eventManager.isEventRunning()) {
            return;
        }

        cancelQueueRetryTask();

        if (!eventManager.tryStartNextQueuedEvent()) {
            scheduleQueueRetry();
        }
    }

    public void scheduleNextAutomaticEvent() {
        scheduleNextAutomaticEvent(resolveRandomDelaySeconds());
    }

    public void scheduleNextAutomaticEvent(int delaySeconds) {
        cancelAnnouncements();
        cancelNextRandomEventTask();

        if (paused || !eventManager.isEventsSystemEnabled() || eventManager.isEventRunning() || eventManager.hasQueuedEvents()) {
            return;
        }

        scheduleAnnouncements(delaySeconds);
        nextEventAtMillis = System.currentTimeMillis() + delaySeconds * 1000L;

        nextRandomEventTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            nextRandomEventTask = null;
            nextEventAtMillis = 0L;

            if (paused || eventManager.isEventRunning()) {
                return;
            }

            if (eventManager.hasQueuedEvents()) {
                onQueueUpdated();
                return;
            }

            if (Bukkit.getOnlinePlayers().isEmpty() && waitsForPlayers()) {
                waitingForPlayers = true;
                plugin.getLogger().fine("No players online, the next event will start once someone joins.");
                return;
            }

            if (!eventManager.startAutomaticEvent()) {
                scheduleNextAutomaticEvent();
            }
        }, Math.max(1L, delaySeconds * 20L));
    }

    /** Called when a player joins, so an empty server doesn't wait a whole interval after someone logs in. */
    public void onPlayerJoin() {
        if (!waitingForPlayers || paused || eventManager.isEventRunning() || !eventManager.isEventsSystemEnabled()) {
            return;
        }

        waitingForPlayers = false;
        int delay = Math.max(1, plugin.getConfig().getInt("recovery.start-delay-seconds", 60));
        scheduleNextAutomaticEvent(delay);
    }

    /** Stops new automatic and queued events from starting. A running event is left to finish. */
    public boolean pause() {
        if (paused) {
            return false;
        }

        pausedRemainingSeconds = getSecondsUntilNextEvent();
        paused = true;
        waitingForPlayers = false;
        stop();
        return true;
    }

    public boolean resume() {
        if (!paused) {
            return false;
        }

        paused = false;
        int remaining = pausedRemainingSeconds;
        pausedRemainingSeconds = -1;

        if (!eventManager.isEventsSystemEnabled() || eventManager.isEventRunning()) {
            return true;
        }

        if (eventManager.hasQueuedEvents()) {
            onQueueUpdated();
        } else if (remaining > 0) {
            scheduleNextAutomaticEvent(remaining);
        } else {
            scheduleNextAutomaticEvent();
        }

        return true;
    }

    public boolean isPaused() {
        return paused;
    }

    public boolean isWaitingForPlayers() {
        return waitingForPlayers;
    }

    /** Seconds until the next automatic event, the frozen value while paused, or -1 if none is scheduled. */
    public int getSecondsUntilNextEvent() {
        if (paused) {
            return pausedRemainingSeconds;
        }

        if (nextRandomEventTask == null || nextEventAtMillis <= 0L) {
            return -1;
        }

        return (int) Math.max(1L, (nextEventAtMillis - System.currentTimeMillis() + 999L) / 1000L);
    }

    private boolean waitsForPlayers() {
        return "wait-for-player".equalsIgnoreCase(plugin.getConfig().getString("recovery.when-empty", "wait-for-player"));
    }

    public void scheduleQueueRetry() {
        cancelQueueRetryTask();

        if (paused || !eventManager.isEventsSystemEnabled() || eventManager.isEventRunning() || !eventManager.hasQueuedEvents()) {
            return;
        }

        int retrySeconds = Math.max(5, plugin.getConfig().getInt("queue.retry-delay-seconds", 15));
        queueRetryTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            queueRetryTask = null;

            if (paused || eventManager.isEventRunning() || !eventManager.hasQueuedEvents()) {
                return;
            }

            if (!eventManager.tryStartNextQueuedEvent()) {
                scheduleQueueRetry();
            }
        }, retrySeconds * 20L);
    }

    private int resolveRandomDelaySeconds() {
        int minSeconds = Math.max(0, plugin.getConfig().getInt("events.min-interval"));
        int maxSeconds = Math.max(minSeconds, plugin.getConfig().getInt("events.max-interval", minSeconds));
        return maxSeconds == minSeconds
                ? minSeconds
                : minSeconds + random.nextInt(maxSeconds - minSeconds + 1);
    }

    private void scheduleAnnouncements(int delaySeconds) {
        List<Integer> times = plugin.getConfig().getIntegerList("announcements.times");
        if (times.isEmpty()) {
            return;
        }

        times.sort(Comparator.reverseOrder());

        for (int minutes : times) {
            int announcementDelaySeconds = delaySeconds - (minutes * 60);
            if (minutes <= 0 || announcementDelaySeconds < 0) {
                continue;
            }

            BukkitTask task = Bukkit.getScheduler().runTaskLater(
                    plugin,
                    () -> Bukkit.broadcastMessage(
                            lang.getWithPrefix("announcement.starting-in", "%time%", String.valueOf(minutes))
                    ),
                    announcementDelaySeconds * 20L
            );

            announcementTasks.add(task);
        }
    }

    private void cancelAnnouncements() {
        for (BukkitTask task : announcementTasks) {
            task.cancel();
        }
        announcementTasks.clear();
    }

    private void cancelNextRandomEventTask() {
        if (nextRandomEventTask != null) {
            nextRandomEventTask.cancel();
            nextRandomEventTask = null;
        }
        nextEventAtMillis = 0L;
    }

    private void cancelQueueRetryTask() {
        if (queueRetryTask != null) {
            queueRetryTask.cancel();
            queueRetryTask = null;
        }
    }
}
