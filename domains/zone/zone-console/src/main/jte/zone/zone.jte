@import com.naturalist.zone.console.ZoneViews

@param ZoneViews.ZonePage zone
@param String csrfParam = ""
@param String csrfToken = ""

@template.layout.page(title = zone.name(), content = @`
    <h1>${zone.name()}</h1>
    <p>${zone.typeLabel()} &middot; ${zone.sharingLabel()}@if(!zone.owned()) &middot; Owned by ${zone.owner()}@endif</p>
    @if(!zone.errors().isEmpty())
        <div class="error" role="alert">
            <ul>
                @for(String message : zone.errors())
                    <li>${message}</li>
                @endfor
            </ul>
        </div>
    @endif
    @if(zone.owned())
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
            </fieldset>
            <button type="submit">Save sharing</button>
        </form>
    @endif
    <p><a href="/zones">Back to your zones</a></p>
`)
