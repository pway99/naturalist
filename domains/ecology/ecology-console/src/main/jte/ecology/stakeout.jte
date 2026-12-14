@import com.naturalist.ecology.console.LogViews

@param LogViews.StakeoutPage stakeout
@param String csrfParam = ""
@param String csrfToken = ""

@template.layout.page(title = "Stakeout", content = @`
    <h1>Stakeout</h1>
    <p>${stakeout.when()} · ${stakeout.duration()}@if(!stakeout.place().isEmpty()) · ${stakeout.place()}@endif</p>
    <h2>What you watched</h2>
    <p>${stakeout.target().label()}
        @if(stakeout.target().patternHref() != null)
            <a class="log-small" href="${stakeout.target().patternHref()}">Patterns</a>
        @endif
    </p>
    <h2>What came</h2>
    @if(stakeout.found().isEmpty())
        <p>Nothing came. That is worth knowing too.</p>
    @else
        <ul class="log-list">
            @for(LogViews.ParticipantLine line : stakeout.found())
                <li>${line.label()} × ${line.count()}
                    @if(line.patternHref() != null)
                        <a class="log-small" href="${line.patternHref()}">Patterns</a>
                    @endif
                </li>
            @endfor
        </ul>
    @endif
    @if(stakeout.notes() != null)
        <h2>Notes</h2>
        <p class="log-text">${stakeout.notes()}</p>
    @endif
    @template.ecology.conditions(box = stakeout.conditions())
    @if(!stakeout.stories().isEmpty())
        <h2>Stories</h2>
        <ul class="log-list">
            @for(LogViews.Link story : stakeout.stories())
                <li><a href="${story.href()}">${story.label()}</a></li>
            @endfor
        </ul>
    @endif
    <div class="log-actions">
        <a role="button" class="secondary" href="/log/stakeouts/${stakeout.id()}/edit">Edit</a>
        <form method="post" action="/log/stakeouts/${stakeout.id()}/delete" class="log-inline"
              onsubmit="return confirm('Delete this stakeout?');">
            @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
            <button type="submit" class="secondary">Delete</button>
        </form>
        <a href="/log">Back to my log</a>
    </div>
`)
