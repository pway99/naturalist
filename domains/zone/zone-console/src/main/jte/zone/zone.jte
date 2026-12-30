@import com.naturalist.zone.console.ZoneViews

@param ZoneViews.ZonePage zone
@param String csrfParam = ""
@param String csrfToken = ""

@template.layout.page(title = zone.name(), content = @`
    <h1>${zone.name()}</h1>
    <p>${zone.typeLabel()} &middot; ${zone.sharingLabel()}@if(!zone.owned()) &middot; Owned by ${zone.owner()}@endif</p>
    <p><a href="/journal/zones/${zone.id()}/network">Who visits what</a>: the plants and visitors you have seen
        together here.</p>
    !{String watchHref = "/journal/stakeouts/zone/new?zone=" + zone.id();}
    @if(zone.next().stream().noneMatch(next -> next.href().equals(watchHref)))
        <p><a href="${watchHref}">Watch this zone</a></p>
    @endif
    @if(!zone.errors().isEmpty())
        <div class="error" role="alert">
            <ul>
                @for(String message : zone.errors())
                    <li>${message}</li>
                @endfor
            </ul>
        </div>
    @endif
    @if(!zone.note().isEmpty())
        <p class="error" role="status">${zone.note()}</p>
    @endif
    @for(ZoneViews.Next next : zone.next())
        <p><a role="button" href="${next.href()}">${next.label()}</a></p>
    @endfor
    <h2>Photos</h2>
    @if(zone.gallery().isEmpty())
        <p>No photos yet.</p>
    @else
        @for(ZoneViews.Day day : zone.gallery())
            <h3><time datetime="${day.iso()}">${day.label()}</time></h3>
            <ul class="zone-photos">
                @for(ZoneViews.PhotoTile photo : day.photos())
                    <li>
                        <a href="${photo.photoHref()}" data-photo-view><img src="${photo.tileHref()}" alt="A photo of ${zone.name()} on ${day.label()}" loading="lazy"></a>
                        @if(zone.owned())
                            <form method="post" action="${photo.removeAction()}" onsubmit="return confirm('Remove this photo?');">
                                @template.zone.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
                                <button type="submit" class="secondary">Remove</button>
                            </form>
                        @endif
                    </li>
                @endfor
            </ul>
        @endfor
    @endif
    @if(zone.owned())
        <form method="post" action="/zones/${zone.id()}/photos" enctype="multipart/form-data">
            @template.zone.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
            <label>Add photos (up to 10)
                <input type="file" name="photos" accept="image/*" multiple required>
            </label>
            <label>Photos taken on
                <input type="date" name="takenOn" value="${zone.takenOn()}" max="${zone.today()}">
            </label>
            <button type="submit">Add photos</button>
        </form>
        <h2>Your controls</h2>
        <form method="post" action="/zones/${zone.id()}/name">
            @template.zone.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
            <label>Name
                <input type="text" name="name" maxlength="64" value="${zone.nameField()}" required>
            </label>
            <button type="submit">Rename</button>
        </form>
        <form method="post" action="/zones/${zone.id()}/type">
            @template.zone.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
            <label>Type
                <select name="type" required>
                    @for(ZoneViews.Choice choice : zone.types())
                        <option value="${choice.value()}" selected="${choice.selected()}">${choice.label()}</option>
                    @endfor
                </select>
            </label>
            <button type="submit">Save type</button>
        </form>
        <form method="post" action="/zones/${zone.id()}/sharing">
            @template.zone.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
            <fieldset>
                <legend>Who sees it</legend>
                @for(ZoneViews.Choice choice : zone.sharings())
                    <label>
                        <input type="radio" name="sharing" value="${choice.value()}" checked="${choice.selected()}">
                        ${choice.label()}
                    </label>
                @endfor
                <small>Everyone means every naturalist signed in to this site; they see the zone's name, type and photos with your handle.</small>
            </fieldset>
            <button type="submit">Save sharing</button>
        </form>
    @endif
    <p><a href="/zones">Back to your zones</a></p>
`)
