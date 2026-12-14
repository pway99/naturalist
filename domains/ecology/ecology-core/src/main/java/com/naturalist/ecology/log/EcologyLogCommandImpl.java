package com.naturalist.ecology.log;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/**
 * The {@link LogCommand} namespace: hands out the nested commands and does nothing else.
 */
@DomainService
class EcologyLogCommandImpl implements LogCommand {

    private final SightingCommand sightingCommand;
    private final WatchCommand watchCommand;
    private final StoryCommand storyCommand;
    private final PhotoCommand photoCommand;

    EcologyLogCommandImpl(SightingCommand sightingCommand, WatchCommand watchCommand, StoryCommand storyCommand,
                          PhotoCommand photoCommand) {
        this.sightingCommand = Objects.requireNonNull(sightingCommand, "sightingCommand");
        this.watchCommand = Objects.requireNonNull(watchCommand, "watchCommand");
        this.storyCommand = Objects.requireNonNull(storyCommand, "storyCommand");
        this.photoCommand = Objects.requireNonNull(photoCommand, "photoCommand");
    }

    @Override
    public SightingCommand sightings() {
        return sightingCommand;
    }

    @Override
    public WatchCommand watches() {
        return watchCommand;
    }

    @Override
    public StoryCommand stories() {
        return storyCommand;
    }

    @Override
    public PhotoCommand photos() {
        return photoCommand;
    }
}
