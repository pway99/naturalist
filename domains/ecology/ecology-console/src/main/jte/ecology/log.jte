@import com.naturalist.ecology.console.LogViews

@param LogViews.LogPage log
@param String csrfParam = ""
@param String csrfToken = ""

@template.layout.page(title = "My log", content = @`
    <h1>My log</h1>
    <p>What you saw, what you watched, and the stories you wrote. Only you can see this.</p>
    <p class="log-actions">
        <a role="button" href="/log/sightings/new">Log a sighting</a>
        <a role="button" class="secondary" href="/log/stakeouts/new">Log a stakeout</a>
        <a role="button" class="secondary" href="/log/stories/new">Write a story</a>
    </p>
    @if(log.rows().isEmpty())
        <p>Nothing here yet. Log your first sighting.</p>
    @else
        <ul class="log-list">
            @for(LogViews.Row row : log.rows())
                <li class="log-row">
                    <span class="log-kind log-kind-${row.kind().toLowerCase()}">${row.kind()}</span>
                    <a href="${row.href()}">${row.title()}</a>
                    @if(!row.detail().isEmpty())
                        <span class="log-detail">${row.detail()}</span>
                    @endif
                </li>
            @endfor
        </ul>
        <p class="log-actions">
            @if(log.hasNewer())
                <a href="/log">Newest</a>
            @endif
            @if(log.hasOlder())
                <a href="${log.olderHref()}">Older</a>
            @endif
        </p>
    @endif
    <footer class="log-footer">
        <h2>Earlier sightings</h2>
        <p>Sightings you recorded before the log are in your collections:</p>
        <ul class="log-list">
            <li>
                <form method="post" action="/insects/collection-lens" class="log-inline">
                    @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
                    <input type="hidden" name="return" value="/insects/species">
                    <button type="submit" name="on" value="true" class="secondary">Your insect collection</button>
                </form>
            </li>
            <li><a href="/plants/species">Your plant collection</a></li>
        </ul>
    </footer>
`)
