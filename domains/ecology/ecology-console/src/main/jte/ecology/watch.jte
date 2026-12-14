@import com.naturalist.ecology.console.LogViews

@param LogViews.WatchPage watch
@param String csrfParam = ""
@param String csrfToken = ""

@template.layout.page(title = "Watch", content = @`
    <h1>Watch</h1>
    <p>${watch.when()} · ${watch.duration()}@if(!watch.place().isEmpty()) · ${watch.place()}@endif</p>
    <h2>What you watched</h2>
    <p>${watch.target().label()}
        @if(watch.target().patternHref() != null)
            <a class="log-small" href="${watch.target().patternHref()}">Patterns</a>
        @endif
    </p>
    <h2>What came</h2>
    @if(watch.found().isEmpty())
        <p>Nothing came. That is worth knowing too.</p>
    @else
        <ul class="log-list">
            @for(LogViews.ParticipantLine line : watch.found())
                <li>${line.label()} × ${line.count()}
                    @if(line.patternHref() != null)
                        <a class="log-small" href="${line.patternHref()}">Patterns</a>
                    @endif
                </li>
            @endfor
        </ul>
    @endif
    @if(watch.notes() != null)
        <h2>Notes</h2>
        <p class="log-text">${watch.notes()}</p>
    @endif
    @template.ecology.conditions(box = watch.conditions())
    @if(!watch.stories().isEmpty())
        <h2>Stories</h2>
        <ul class="log-list">
            @for(LogViews.Link story : watch.stories())
                <li><a href="${story.href()}">${story.label()}</a></li>
            @endfor
        </ul>
    @endif
    <div class="log-actions">
        <a role="button" class="secondary" href="/log/watches/${watch.id()}/edit">Edit</a>
        <form method="post" action="/log/watches/${watch.id()}/delete" class="log-inline"
              onsubmit="return confirm('Delete this watch?');">
            @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
            <button type="submit" class="secondary">Delete</button>
        </form>
        <a href="/log">Back to my log</a>
    </div>
`)
