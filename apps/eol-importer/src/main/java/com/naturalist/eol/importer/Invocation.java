package com.naturalist.eol.importer;

import com.naturalist.observability.Observer;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A parsed command line: the command, then {@code --option value} pairs. {@link #parse} refuses an unknown command,
 * an unknown option, an option without a value, and a command missing one of its required options, naming every
 * problem and the usage.
 */
public record Invocation(String command, Map<String, String> options) {

    private static final Observer observer = Observer.forClass(Invocation.class);

    /**
     * Parses {@code args}: the command first, then options from {@code options}; {@code required} names, per
     * command, the options it cannot do without.
     */
    public static Invocation parse(List<String> args, Set<String> commands, Set<String> options,
                                   Map<String, List<String>> required, String usage) {
        String command = args == null || args.isEmpty() ? null : args.get(0);
        Map<String, String> given = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        for (int i = 1; args != null && i < args.size(); i += 2) {
            if (!options.contains(args.get(i))) {
                problems.add("unknown option " + args.get(i));
            } else if (i + 1 >= args.size() || StringUtils.isBlank(args.get(i + 1))) {
                problems.add(args.get(i) + " needs a value");
            } else {
                given.put(args.get(i), args.get(i + 1));
            }
        }
        for (String option : required.getOrDefault(command, List.of())) {
            if (!given.containsKey(option)) {
                problems.add(command + " needs " + option);
            }
        }
        observer.state("parse", s -> s
                .isTrue(command != null && commands.contains(command), "knownCommand")
                .isTrue(problems.isEmpty(), "wellFormedOptions"))
                .throwWhenInvalid(() -> new IllegalArgumentException(
                        (problems.isEmpty() ? "unknown command " + command : String.join("; ", problems)) + "\n" + usage));
        return new Invocation(command, given);
    }

    public @Nullable String option(String name, @Nullable String fallback) {
        return options.getOrDefault(name, fallback);
    }
}
