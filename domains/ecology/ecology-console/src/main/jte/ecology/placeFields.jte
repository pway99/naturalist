@import com.naturalist.ecology.console.JournalViews

@param JournalViews.PlaceChoices places
@param String then

@if(!places.available())
    <p class="journal-thin" role="status">Your garden has no zones yet, so conditions can't be looked up.</p>
@else
    <label>Zone (optional)
        <select name="zone">
            <option value="">None</option>
            @for(JournalViews.Choice choice : places.zones())
                <option value="${choice.value()}" selected="${choice.value().equals(places.zone())}">${choice.label()}</option>
            @endfor
        </select>
    </label>
    <label>Sub-zone (optional)
        <select name="subZone">
            <option value="">None</option>
            @for(JournalViews.SubZoneChoice choice : places.subZones())
                <option value="${choice.value()}" selected="${choice.value().equals(places.subZone())}">${choice.zone().isEmpty() ? choice.label() : choice.zone() + ": " + choice.label()}</option>
            @endfor
        </select>
    </label>
@endif
@if(places.addZone())
    <p><a href="/zones/new?then=${then}">Add a zone</a></p>
@endif
