@import com.naturalist.ecology.console.LogViews

@param LogViews.SightingPage sighting
@param String csrfParam = ""
@param String csrfToken = ""

@template.layout.page(title = "Sighting", content = @`
    <h1>Sighting</h1>
    <p>${sighting.when()}@if(!sighting.place().isEmpty()) · ${sighting.place()}@endif</p>
    @if(!sighting.error().isEmpty())
        <p class="error" role="alert">${sighting.error()}</p>
    @endif
    <h2>Who took part</h2>
    <ul class="log-list">
        @for(LogViews.ParticipantLine line : sighting.participants())
            <li>
                ${line.label()}@if(!line.count().isEmpty()) × ${line.count()}@endif@if(!line.stage().isEmpty()) <small>(${line.stage()})</small>@endif
                @if(line.patternHref() != null)
                    <a class="log-small" href="${line.patternHref()}">Patterns</a>
                @endif
            </li>
        @endfor
    </ul>
    @if(!sighting.interactions().isEmpty())
        <h2>What happened</h2>
        <ul class="log-list">
            @for(LogViews.InteractionLine line : sighting.interactions())
                <li>${line.subject()} ${line.kind()} ${line.object()}</li>
            @endfor
        </ul>
    @endif
    @if(sighting.notes() != null)
        <h2>Notes</h2>
        <p class="log-text">${sighting.notes()}</p>
    @endif
    @template.ecology.conditions(box = sighting.conditions())
    <h2>Photos</h2>
    @if(sighting.photos().isEmpty())
        <p>No photos yet.</p>
    @else
        <ul class="log-photos">
            @for(LogViews.PhotoTile photo : sighting.photos())
                <li>
                    <a href="${photo.photoHref()}"><img src="${photo.tileHref()}" alt="A photo of this sighting" loading="lazy"></a>
                    <form method="post" action="${photo.removeAction()}" class="log-inline"
                          onsubmit="return confirm('Remove this photo?');">
                        @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
                        <button type="submit" class="secondary log-small">Remove</button>
                    </form>
                </li>
            @endfor
        </ul>
    @endif
    <form method="post" action="/log/sightings/${sighting.id()}/photos" enctype="multipart/form-data" class="log-form">
        @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
        <label>Add a photo <input type="file" name="image" accept="image/*" required></label>
        <button type="submit">Add photo</button>
    </form>
    @if(!sighting.stories().isEmpty())
        <h2>Stories</h2>
        <ul class="log-list">
            @for(LogViews.Link story : sighting.stories())
                <li><a href="${story.href()}">${story.label()}</a></li>
            @endfor
        </ul>
    @endif
    <div class="log-actions">
        <a role="button" class="secondary" href="/log/sightings/${sighting.id()}/edit">Edit</a>
        <form method="post" action="/log/sightings/${sighting.id()}/delete" class="log-inline"
              onsubmit="return confirm('Delete this sighting and its photos?');">
            @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
            <button type="submit" class="secondary">Delete</button>
        </form>
        <a href="/log">Back to my log</a>
    </div>
`)
