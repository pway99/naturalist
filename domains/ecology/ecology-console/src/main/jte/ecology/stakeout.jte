@import com.naturalist.ecology.console.JournalViews

@param JournalViews.StakeoutPage stakeout
@param String csrfParam = ""
@param String csrfToken = ""

@template.layout.page(title = "Stakeout", content = @`
    <h1>Stakeout</h1>
    <p>${stakeout.when()} · ${stakeout.duration()}@if(!stakeout.place().isEmpty()) · ${stakeout.place()}@endif</p>
    @if(stakeout.target() != null)
        <h2>What you watched</h2>
        <p>${stakeout.target().label()}
            @if(stakeout.target().patternHref() != null)
                <a class="journal-small" href="${stakeout.target().patternHref()}">Patterns</a>
            @endif
        </p>
        <h2>What came</h2>
    @else
        <h2>What you saw</h2>
    @endif
    @if(stakeout.found().isEmpty())
        <p>Nothing came. That is worth knowing too.</p>
    @else
        <ul class="journal-list">
            @for(JournalViews.ParticipantLine line : stakeout.found())
                <li>${line.label()}@if(!line.count().isEmpty()) × ${line.count()}@endif
                    @if(line.patternHref() != null)
                        <a class="journal-small" href="${line.patternHref()}">Patterns</a>
                    @endif
                </li>
            @endfor
        </ul>
    @endif
    @if(stakeout.notes() != null)
        <h2>Notes</h2>
        <p class="journal-text">${stakeout.notes()}</p>
    @endif
    @template.ecology.conditions(box = stakeout.conditions())
    @if(!stakeout.stories().isEmpty())
        <h2>Stories</h2>
        <ul class="journal-list">
            @for(JournalViews.Link story : stakeout.stories())
                <li><a href="${story.href()}">${story.label()}</a></li>
            @endfor
        </ul>
    @endif
    <div class="journal-actions">
        <a role="button" class="secondary" href="/journal/stakeouts/${stakeout.id()}/edit">Edit</a>
        <form method="post" action="/journal/stakeouts/${stakeout.id()}/delete" class="journal-inline"
              onsubmit="return confirm('Delete this stakeout?');">
            @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
            <button type="submit" class="secondary">Delete</button>
        </form>
        <a href="/journal">Back to my journal</a>
    </div>
`)
