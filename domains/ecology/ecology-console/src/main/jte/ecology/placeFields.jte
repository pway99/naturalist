@import com.naturalist.ecology.console.JournalViews

@param JournalViews.PlaceChoices places
@param String then
@param boolean required = false

@if(!places.available())
    @if(!required)
        <p class="journal-thin" role="status">Your garden has no zones yet, so conditions can't be looked up.</p>
    @elseif(places.unreadable())
        <p class="journal-thin" role="status">Your zones can't be shown just now. Try again in a moment.</p>
    @else
        <p class="journal-thin" role="status">Add a zone first, then you can watch it.</p>
    @endif
@else
    <label>${required ? "Zone" : "Zone (optional)"}
        <select name="zone" required="${required}">
            <option value="">${required ? "Choose a zone" : "None"}</option>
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
@if(places.addZone() && !(required && places.unreadable()))
    <p><a href="/zones/new?then=${then}">Add a zone</a></p>
@endif
