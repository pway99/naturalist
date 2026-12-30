@import com.naturalist.ecology.console.JournalViews

@param JournalViews.ZoneStakeoutView form
@param String csrfParam = ""
@param String csrfToken = ""

@template.layout.page(title = form.heading(), content = @`
    <h1>${form.heading()}</h1>
    @if(!form.errors().isEmpty())
        <div class="error" role="alert">
            <ul class="journal-list">
                @for(String message : form.errors())
                    <li>${message}</li>
                @endfor
            </ul>
        </div>
    @endif
    @if(!form.places().available() && form.errors().isEmpty())
        @if(form.places().unreadable())
            <p role="status">Your zones can't be shown just now. Try again in a moment.</p>
        @else
            <p>Add a zone first, then you can watch it.</p>
            <p><a href="/zones/new?then=zone-stakeout">Add a zone</a></p>
        @endif
    @else
        <form method="post" action="${form.action()}" class="journal-form">
            @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
            <input type="hidden" name="watch" value="zone">
            <label>When the stakeout began
                <input type="datetime-local" name="startedOn" value="${form.startedOn()}" required>
            </label>
            <label>Minutes watched (1 to 240)
                <input type="number" name="minutes" min="1" max="240" value="${form.minutes()}" required>
            </label>
            @template.ecology.placeFields(places = form.places(), then = "zone-stakeout", required = true)

            <fieldset>
                <legend>What you saw (leave empty if nothing came)</legend>
                <p class="journal-thin">Look under a leaf, dig in the soil, look up into the trees.</p>
                <div id="spotted">
                    @for(JournalViews.SpottedRow row : form.spotted())
                        @template.ecology.spottedRow(row = row, wheres = form.wheres())
                    @endfor
                </div>
                <button type="button" class="secondary" data-add="spotted-row" data-into="spotted">Add something you saw</button>
            </fieldset>

            <label>Notes (optional)
                <textarea name="notes" rows="4" maxlength="2000">${form.notes()}</textarea>
            </label>

            <div class="journal-actions">
                <button type="submit">Save</button>
                <a href="${form.cancelHref()}">Cancel</a>
            </div>
        </form>

        <template id="spotted-row">
            @template.ecology.spottedRow(row = JournalViews.SpottedRow.BLANK, wheres = form.wheres())
        </template>
        @template.ecology.pickerScript()
    @endif
`)
