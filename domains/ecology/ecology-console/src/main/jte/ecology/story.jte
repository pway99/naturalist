@import com.naturalist.ecology.console.LogViews

@param LogViews.StoryPage story
@param String csrfParam = ""
@param String csrfToken = ""

@template.layout.page(title = story.title(), content = @`
    <h1>${story.title()}</h1>
    <p>Written ${story.writtenOn()}</p>
    <p class="log-text">${story.body()}</p>
    @if(!story.sightings().isEmpty() || !story.stakeouts().isEmpty())
        <h2>Drawn from</h2>
        <ul class="log-list">
            @for(LogViews.Link link : story.sightings())
                <li><a href="${link.href()}">${link.label()}</a></li>
            @endfor
            @for(LogViews.Link link : story.stakeouts())
                <li><a href="${link.href()}">${link.label()}</a></li>
            @endfor
        </ul>
    @endif
    <div class="log-actions">
        <a role="button" class="secondary" href="/log/stories/${story.id()}/edit">Edit</a>
        <form method="post" action="/log/stories/${story.id()}/delete" class="log-inline"
              onsubmit="return confirm('Delete this story?');">
            @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
            <button type="submit" class="secondary">Delete</button>
        </form>
        <a href="/log">Back to my log</a>
    </div>
`)
