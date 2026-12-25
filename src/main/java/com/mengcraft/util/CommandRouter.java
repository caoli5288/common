package com.mengcraft.util;

import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import lombok.AccessLevel;
import lombok.Data;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

public class CommandRouter {

    private final String label;
    private Map<String, CommandRouter> literals;
    private List<CommandRouter> arguments;
    private BiFunction<CommandSender, Context, List<String>> completion;
    private BiFunction<CommandSender, Context, Boolean> execution;
    private BiPredicate<CommandSender, Context> validation;

    public CommandRouter() {
        this(null);
    }

    private CommandRouter(String label) {
        this.label = label;
    }

    public List<String> complete(CommandSender console, String[] commands) {
        Context context = new Context(Mode.COMPLETION, commands);
        return look(console, context).complete(console, context);
    }

    private CommandRouter look(CommandSender console, Context context) {
        CommandRouter let = this;
        int length = context.getCommands().length;
        for (int i = 0; i < length; i++) {
            context.index = i;
            CommandRouter look = let.lookup(console, context);
            if (look == null) {
                return let;
            }
            let = look;
        }
        return let;
    }

    public boolean execute(CommandSender console, String[] commands) {
        Context context = new Context(Mode.EXECUTION, commands);
        return look(console, context).execute(console, context);
    }

    private boolean execute(CommandSender console, Context context) {
        if (execution == null) {
            return false;
        }
        return execution.apply(console, context);
    }

    private List<String> complete(CommandSender console, Context context) {
        if (completion != null) {
            return completion.apply(console, context);
        }
        return literals == null ? Collections.emptyList() : new ArrayList<>(literals.keySet());
    }

    private CommandRouter lookup(CommandSender console, Context context) {
        String seg = context.look();
        if (literals != null) {
            CommandRouter literal = literals.get(seg);
            if (literal != null) {
                return literal;
            }
        }
        if (arguments == null) {
            return null;
        }
        boolean completing = context.getMode() == Mode.COMPLETION && context.tail();
        for (CommandRouter cr : arguments) {
            context.tags.put(cr.label, seg);
            if (completing || cr.validate(console, context)) {
                return cr;
            }
            context.tags.remove(cr.label);
        }
        return null;
    }

    private boolean validate(CommandSender console, Context context) {
        return validation == null || validation.test(console, context);
    }

    public CommandRouter addDefined(String define, Consumer<Definition> callback) {
        callback.accept(Definition.ofChild(this, define));
        return this;
    }

    private CommandRouter child(String label, boolean tagged) {
        if (!tagged) {
            if (literals == null) {
                literals = Maps.newHashMap();
            }
            return literals.computeIfAbsent(label, CommandRouter::new);
        }
        if (arguments == null) {
            arguments = Lists.newArrayList();
        }
        for (CommandRouter cr : arguments) {
            if (cr.label.equals(label)) {
                return cr;
            }
        }
        CommandRouter child = new CommandRouter(label);
        arguments.add(child);
        return child;
    }

    public static class Definition {

        private CommandRouter last;
        private final Map<String, CommandRouter> tags = Maps.newHashMap();

        private static Definition ofChild(CommandRouter self, String define) {
            Definition definition = new Definition();
            for (String segment : StringUtils.split(define, ' ')) {
                boolean tagged = segment.startsWith("$");
                String label = tagged ? segment.substring(1) : segment;
                self = self.child(label, tagged);
                definition.last = self;
                if (tagged) {
                    definition.tags.put(label, self);
                }
            }
            return definition;
        }

        public Definition completion(String tag, BiFunction<CommandSender, Context, List<String>> completion) {
            tags.get(tag).completion = completion;
            return this;
        }

        public Definition validation(String tag, BiPredicate<CommandSender, Context> validation) {
            tags.get(tag).validation = validation;
            return this;
        }

        public Definition execution(BiFunction<CommandSender, Context, Boolean> execution) {
            last.execution = execution;
            return this;
        }

        public Definition execution(String tag, BiFunction<CommandSender, Context, Boolean> execution) {
            tags.get(tag).execution = execution;
            return this;
        }
    }

    public enum Mode {
        COMPLETION,
        EXECUTION;
    }

    @Data
    public static class Context {

        @Getter(AccessLevel.NONE)
        private final Map<String, String> tags = Maps.newHashMap();
        private final Mode mode;
        private final String[] commands;
        private int index;

        public String tag(String tag) {
            return tags.get(tag);
        }

        public boolean tail() {
            return index == commands.length - 1;
        }

        public String look() {
            return commands[index];
        }
    }
}
