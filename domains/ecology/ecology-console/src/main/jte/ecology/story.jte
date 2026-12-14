@import com.naturalist.ecology.console.JournalViews

@param JournalViews.StoryPage story
@param String csrfParam = ""
@param String csrfToken = ""

@template.layout.page(title = story.title(), content = @`
    <h1>${story.title()}</h1>
    <p>Written ${story.writtenOn()}</p>
    <p class="journal-text">${story.body()}</p>
    @if(!story.sightings().isEmpty() || !story.stakeouts().isEmpty())
        <h2>Drawn from</h2>
        <ul class="journal-list">
            @for(JournalViews.Link link : story.sightings())
                <li><a href="${link.href()}">${link.label()}</a></li>
            @endfor
            @for(JournalViews.Link link : story.stakeouts())
                <li><a href="${link.href()}">${link.label()}</a></li>
            @endfor
        </ul>
    @endif
    <div class="journal-actions">
        <a role="button" class="secondary" href="/journal/stories/${story.id()}/edit">Edit</a>
        <form method="post" action="/journal/stories/${story.id()}/delete" class="journal-inline"
              onsubmit="return confirm('Delete this story?');">
            @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
            <button type="submit" class="secondary">Delete</button>
        </form>
        <a href="/journal">Back to my journal</a>
    </div>
`)
