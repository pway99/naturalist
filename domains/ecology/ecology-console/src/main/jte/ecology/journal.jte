@import com.naturalist.ecology.console.JournalViews

@param JournalViews.JournalPage journal
@param String csrfParam = ""
@param String csrfToken = ""

@template.layout.page(title = "My journal", content = @`
    <h1>My journal</h1>
    @if(!journal.submitted().isEmpty())
        <p class="journal-notice" role="status">${journal.submitted()}</p>
    @endif
    <p>What you saw, what you watched, and the stories you wrote. Only you can see this.</p>
    <p class="journal-actions">
        <a role="button" href="/journal/sightings/new">Record a sighting</a>
        <a role="button" class="secondary" href="/journal/stakeouts/new">Record a stakeout</a>
        <a role="button" class="secondary" href="/journal/stakeouts/zone/new">Watch a place</a>
        <a role="button" class="secondary" href="/journal/stories/new">Write a story</a>
    </p>
    @if(!journal.pending().isEmpty())
        <h2>Being identified</h2>
        <ul class="journal-list journal-pending">
            @for(JournalViews.PendingRow pending : journal.pending())
                <li class="journal-pending-row"><a href="${pending.href()}">${pending.text()}</a></li>
            @endfor
        </ul>
    @endif
    @if(journal.rows().isEmpty())
        <p>Nothing here yet. Journal your first sighting.</p>
    @else
        <ul class="journal-list">
            @for(JournalViews.Row row : journal.rows())
                <li class="journal-row">
                    <span class="journal-kind journal-kind-${row.kind().toLowerCase()}">${row.kind()}</span>
                    <a href="${row.href()}">${row.title()}</a>
                    @if(!row.detail().isEmpty())
                        <span class="journal-detail">${row.detail()}</span>
                    @endif
                </li>
            @endfor
        </ul>
        <p class="journal-actions">
            @if(journal.hasNewer())
                <a href="/journal">Newest</a>
            @endif
            @if(journal.hasOlder())
                <a href="${journal.olderHref()}">Older</a>
            @endif
        </p>
    @endif
    <footer class="journal-footer">
        <h2>Earlier sightings</h2>
        <p>Sightings you recorded before the journal are in your collections:</p>
        <ul class="journal-list">
            <li>
                <form method="post" action="/insects/collection-lens" class="journal-inline">
                    @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
                    <input type="hidden" name="return" value="/insects/species">
                    <button type="submit" name="on" value="true" class="secondary">Your insect collection</button>
                </form>
            </li>
            <li><a href="/plants/species">Your plant collection</a></li>
        </ul>
    </footer>
`)
