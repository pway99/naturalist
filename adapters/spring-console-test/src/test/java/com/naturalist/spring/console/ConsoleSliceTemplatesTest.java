package com.naturalist.spring.console;

import gg.jte.TemplateEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class ConsoleSliceTemplatesTest {

    private static final Path COMPILED =
            Path.of("jte-classes/gg/jte/generated/ondemand/components/JteinfoPopoverGenerated.class");

    /**
     * An engine loads a template's class only when a page first reaches it, which may be long after it compiled the
     * page, and a cached Spring context keeps its engine while later test classes ask for theirs.
     */
    @Test
    void askingForAnEngine_leavesTheClassesAnEarlierOneCompiled() {
        TemplateEngine first = ConsoleSliceTemplates.create();
        first.prepareForRendering("components/infoPopover.jte");
        assertThat(COMPILED).exists();

        ConsoleSliceTemplates.create();

        assertThat(Files.exists(COMPILED)).isTrue();
    }
}
