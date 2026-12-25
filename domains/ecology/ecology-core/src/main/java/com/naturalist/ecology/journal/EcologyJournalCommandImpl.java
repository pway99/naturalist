package com.naturalist.ecology.journal;

import com.naturalist.infrastructure.DomainService;


/**
 * The {@link JournalCommand} namespace: hands out the nested commands and does nothing else.
 */
@DomainService
class EcologyJournalCommandImpl implements JournalCommand {

    private final SightingCommand sightingCommand;
    private final StakeoutCommand stakeoutCommand;
    private final StoryCommand storyCommand;
    private final PhotoCommand photoCommand;
    private final PendingIdentificationCommand pendingIdentificationCommand;

    EcologyJournalCommandImpl(SightingCommand sightingCommand, StakeoutCommand stakeoutCommand, StoryCommand storyCommand,
                              PhotoCommand photoCommand, PendingIdentificationCommand pendingIdentificationCommand) {
        this.sightingCommand = sightingCommand;
        this.stakeoutCommand = stakeoutCommand;
        this.storyCommand = storyCommand;
        this.photoCommand = photoCommand;
        this.pendingIdentificationCommand = pendingIdentificationCommand;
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

    @Override
    public PendingIdentificationCommand identifications() {
        return pendingIdentificationCommand;
    }
}
