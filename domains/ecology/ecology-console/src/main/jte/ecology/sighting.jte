@import com.naturalist.ecology.console.JournalViews

@param JournalViews.SightingPage sighting
@param String csrfParam = ""
@param String csrfToken = ""
@param String routed = null
@param Boolean routedNotCheckedAgainstEol = null

@template.layout.page(title = "Sighting", content = @`
    <h1>Sighting</h1>
    <p>${sighting.when()}@if(!sighting.place().isEmpty()) · ${sighting.place()}@endif</p>
    @if(routed != null)
        <%-- an identification's routing note, a flash attribute from the form's save: shown once, never from the URL --%>
        <p class="routed-note" role="status"><strong>From the identifier (model-written):</strong> ${routed}</p>
    @endif
    @if(Boolean.TRUE.equals(routedNotCheckedAgainstEol))
        <p class="routed-note" role="status">EOL could not check this answer, so it was placed by the model's own names.</p>
    @endif
    @if(!sighting.error().isEmpty())
        <p class="error" role="alert">${sighting.error()}</p>
    @endif
    <h2>Who took part</h2>
    <ul class="journal-list">
        @for(JournalViews.SightingParticipant participant : sighting.participants())
            !{JournalViews.ParticipantLine line = participant.line();}
            <li>
                ${line.label()}@if(!line.count().isEmpty()) × ${line.count()}@endif@if(!line.stage().isEmpty()) <small>(${line.stage()})</small>@endif
                @if(line.patternHref() != null)
                    <a class="journal-small" href="${line.patternHref()}">Patterns</a>
                @endif
                @if(!participant.photos().isEmpty())
                    <ul class="journal-subject-photos">
                        @for(JournalViews.PhotoTile shown : participant.photos())
                            <li><a href="${shown.photoHref()}"><img src="${shown.tileHref()}" alt="A photo showing ${line.label()}" loading="lazy"></a></li>
                        @endfor
                    </ul>
                @endif
                @if(participant.from() != null)
                    <%-- moves this organism, its tags and any photo shared for it to another organism: its own
                         catalogued ancestors first ("less sure"), then any organism from the picker --%>
                    <details class="journal-correct">
                        <summary class="journal-tags-summary">Correct the identification</summary>
                        @for(JournalViews.CorrectChoice choice : participant.ancestors())
                            <form method="post" action="/journal/sightings/${sighting.id()}/correct" class="journal-inline">
                                @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
                                <input type="hidden" name="from" value="${participant.from()}">
                                <input type="hidden" name="to" value="${choice.value()}">
                                <button type="submit" class="secondary journal-small">${choice.label()}</button>
                            </form>
                        @endfor
                        <form method="post" action="/journal/sightings/${sighting.id()}/correct" class="journal-form">
                            @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
                            <input type="hidden" name="from" value="${participant.from()}">
                            @template.ecology.organism(name = "to", placeholder = "Search for the organism it is")
                            <button type="submit" class="secondary journal-small">Correct</button>
                        </form>
                        <%-- or the organism's EOL page and any other sources: catalogued first when no organism
                             domain holds it yet, and every link is cited for it --%>
                        <form method="post" action="/journal/sightings/${sighting.id()}/correct" class="journal-form">
                            @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
                            <input type="hidden" name="from" value="${participant.from()}">
                            <label class="journal-correct-links">Or give its EOL page
                                <textarea name="links" rows="3" placeholder="EOL page, e.g. https://eol.org/pages/985049 — then any other sources, one per line"></textarea>
                            </label>
                            <button type="submit" class="secondary journal-small">Correct</button>
                        </form>
                    </details>
                @endif
            </li>
        @endfor
    </ul>
    @if(!sighting.interactions().isEmpty())
        <h2>What happened</h2>
        <ul class="journal-list">
            @for(JournalViews.InteractionLine line : sighting.interactions())
                <li>${line.subject()} ${line.kind()} ${line.object()}</li>
            @endfor
        </ul>
    @endif
    @if(sighting.notes() != null)
        <h2>Notes</h2>
        <p class="journal-text">${sighting.notes()}</p>
    @endif
    @template.ecology.conditions(box = sighting.conditions())
    <h2>Photos</h2>
    @if(sighting.photos().isEmpty())
        <p>No photos yet.</p>
    @else
        <ul class="journal-photos">
            @for(JournalViews.PhotoTile photo : sighting.photos())
                <li>
                    <a href="${photo.photoHref()}"><img src="${photo.tileHref()}" alt="A photo of this sighting" loading="lazy"></a>
                    <form method="post" action="${photo.removeAction()}" class="journal-inline"
                          onsubmit="return confirm('Remove this photo?');">
                        @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
                        <button type="submit" class="secondary journal-small">Remove</button>
                    </form>
                    @if(!photo.tags().isEmpty())
                        <details class="journal-tags">
                            <summary class="journal-tags-summary">Who's in it</summary>
                            <form method="post" action="${photo.tagAction()}" class="journal-form">
                                @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
                                @for(JournalViews.TagChoice tag : photo.tags())
                                    <label class="journal-check"><input type="checkbox" name="shows" value="${tag.value()}" checked="${tag.checked()}"> ${tag.label()}</label>
                                @endfor
                                <button type="submit" class="secondary journal-small">Save</button>
                            </form>
                        </details>
                    @endif
                    @if(!photo.shareStatus().isEmpty())
                        <p class="journal-share-status" role="status">${photo.shareStatus()}</p>
                    @endif
                    @for(JournalViews.ShareChoice choice : photo.shareChoices())
                        <form method="post" action="${photo.shareAction()}" class="journal-share">
                            @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
                            <input type="hidden" name="subject" value="${choice.value()}">
                            <input type="hidden" name="back" value="/journal/sightings/${sighting.id()}">
                            <button type="submit" class="secondary journal-small">Share on the ${choice.label()} page</button>
                        </form>
                    @endfor
                </li>
            @endfor
        </ul>
    @endif
    <form method="post" action="/journal/sightings/${sighting.id()}/photos" enctype="multipart/form-data" class="journal-form">
        @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
        <label>Add a photo <input type="file" name="image" accept="image/*" required></label>
        <button type="submit">Add photo</button>
    </form>
    @if(!sighting.stories().isEmpty())
        <h2>Stories</h2>
        <ul class="journal-list">
            @for(JournalViews.Link story : sighting.stories())
                <li><a href="${story.href()}">${story.label()}</a></li>
            @endfor
        </ul>
    @endif
    <div class="journal-actions">
        <a role="button" class="secondary" href="/journal/sightings/${sighting.id()}/edit">Edit</a>
        <form method="post" action="/journal/sightings/${sighting.id()}/delete" class="journal-inline"
              onsubmit="return confirm('Delete this sighting and its photos?');">
            @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
            <button type="submit" class="secondary">Delete</button>
        </form>
        <a href="/journal">Back to my journal</a>
    </div>
    @template.ecology.pickerScript()
`)
