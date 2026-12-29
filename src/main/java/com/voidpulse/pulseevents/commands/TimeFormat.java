package com.voidpulse.pulseevents.commands;

final class TimeFormat {

    private TimeFormat() {
    }

    /** 75 -> "1m 15s", 40 -> "40s". */
    static String seconds(int totalSeconds) {
        int minutes = totalSeconds / 60;
        int seconds = totalSeconds % 60;
        if (minutes == 0) {
            return seconds + "s";
        }
        return seconds == 0 ? minutes + "m" : minutes + "m " + seconds + "s";
    }
}
