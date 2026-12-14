@import com.naturalist.ecology.console.LogViews

@param LogViews.PlaceChoices places

@if(!places.available())
    <p class="log-thin" role="status">Your garden has no zones yet, so conditions can't be looked up.</p>
@else
    <label>Zone (optional)
        <select name="zone">
            <option value="">None</option>
            @for(LogViews.Choice choice : places.zones())
                <option value="${choice.value()}" selected="${choice.value().equals(places.zone())}">${choice.label()}</option>
            @endfor
        </select>
    </label>
    <label>Sub-zone (optional)
        <select name="subZone">
            <option value="">None</option>
            @for(LogViews.SubZoneChoice choice : places.subZones())
                <option value="${choice.value()}" selected="${choice.value().equals(places.subZone())}">${choice.zone().isEmpty() ? choice.label() : choice.zone() + ": " + choice.label()}</option>
            @endfor
        </select>
    </label>
@endif
