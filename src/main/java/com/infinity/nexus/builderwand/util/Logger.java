package com.infinity.nexus.builderwand.util;

import com.hypixel.hytale.logger.HytaleLogger;
import com.infinity.nexus.builderwand.BuilderWand;

public class Logger {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();

    /**
     * Logs a debug message if debug mode is enabled in the configuration.
     *
     * @param message The message to log.
     */
    public static void debug(String message) {
        if (BuilderWand.getInstance().getConfig().isDebug()) {
            LOGGER.atInfo().log("[DEBUG] " + message);
        }
    }

    /**
     * Logs a debug message with format if debug mode is enabled.
     *
     * @param format The format string.
     * @param args   The arguments to format.
     */
    public static void debug(String format, Object... args) {
        if (BuilderWand.getInstance().getConfig().isDebug()) {
            LOGGER.atInfo().log("[DEBUG] " + String.format(format, args));
        }
    }

    /**
     * Always logs an info message.
     *
     * @param message The message to log.
     */
    public static void info(String message) {
        LOGGER.atInfo().log(message);
    }

    /**
     * Always logs a warning message.
     *
     * @param message The message to log.
     */
    public static void warn(String message) {
        LOGGER.atWarning().log(message);
    }


    /**
     * Logs an error message and the exception.
     *
     * @param message   The message to log.
     * @param throwable The exception.
     */
    public static void error(String message, Throwable throwable) {
        LOGGER.atSevere().withCause(throwable).log(message);
    }
}
