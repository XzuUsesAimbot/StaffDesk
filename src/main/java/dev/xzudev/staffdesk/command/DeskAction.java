package dev.xzudev.staffdesk.command;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;

/** Single catalogue for dispatch, permissions, help and completion. */
public enum DeskAction {
    HELP, VERSION, RELOAD, GUI;

    public String label() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String permission() {
        return this == GUI ? "staffdesk.reports" : "staffdesk." + label();
    }

    public static Optional<DeskAction> parse(String[] arguments) {
        if (arguments.length == 0) return Optional.of(HELP);
        if (arguments.length != 1) return Optional.empty();
        return Arrays.stream(values()).filter(action -> action.label().equalsIgnoreCase(arguments[0])).findFirst();
    }

    public static List<String> visible(String prefix, Predicate<String> permitted) {
        String normalized = prefix.toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(action -> permitted.test(action.permission()))
                .map(DeskAction::label).filter(label -> label.startsWith(normalized)).toList();
    }
}
