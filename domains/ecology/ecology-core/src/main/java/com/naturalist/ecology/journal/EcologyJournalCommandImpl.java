package com.naturalist.ecology.journal;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/**
 * The {@link JournalCommand} namespace: hands out the nested commands and does nothing else.
 */
@DomainService
class EcologyJournalCommandImpl implements JournalCommand {

    private final SightingCommand sightingCommand;
    private final StakeoutCommand stakeoutCommand;
    private final StoryCommand storyCommand;
    private final PhotoCommand photoCommand;

    EcologyJournalCommandImpl(SightingCommand sightingCommand, StakeoutCommand stakeoutCommand, StoryCommand storyCommand,
                              PhotoCommand photoCommand) {
        this.sightingCommand = Objects.requireNonNull(sightingCommand, "sightingCommand");
        this.stakeoutCommand = Objects.requireNonNull(stakeoutCommand, "stakeoutCommand");
        this.storyCommand = Objects.requireNonNull(storyCommand, "storyCommand");
        this.photoCommand = Objects.requireNonNull(photoCommand, "photoCommand");
    }

    @Override
    public SightingCommand sightings() {
        return sightingCommand;
    }

    @Override
    public StakeoutCommand stakeouts() {
        return stakeoutCommand;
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
