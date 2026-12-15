@import com.naturalist.ecology.console.JournalViews

@param JournalViews.StakeoutForm form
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
    <form method="post" action="${form.action()}" class="journal-form">
        @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
        <label>When the stakeout began
            <input type="datetime-local" name="startedOn" value="${form.startedOn()}" required>
        </label>
        <label>Minutes watched (1 to 240)
            <input type="number" name="minutes" min="1" max="240" value="${form.minutes()}" required>
        </label>

        <fieldset>
            <legend>What you watched</legend>
            <div data-row="target">
                @template.ecology.organism(name = "targetRef", value = form.target().ref(), label = form.target().label())
            </div>
        </fieldset>

        <fieldset>
            <legend>What came to it (leave empty if nothing did)</legend>
            <div id="found">
                @for(JournalViews.FoundRow row : form.found())
                    <div class="journal-row-fields" data-row="found">
                        @template.ecology.organism(name = "foundRef", value = row.ref(), label = row.label())
                        @template.ecology.kindSelect(name = "foundKind", selected = row.kind(), kinds = form.kinds())
                        <input type="number" name="foundCount" min="1" value="${row.count()}" placeholder="How many" aria-label="How many">
                        <button type="button" class="secondary journal-small" data-remove-row>Remove</button>
                    </div>
                @endfor
            </div>
            <button type="button" class="secondary" data-add="found-row" data-into="found">Add a visitor</button>
        </fieldset>

        @template.ecology.placeFields(places = form.places(), then = "stakeout")
        <label>Notes (optional)
            <textarea name="notes" rows="4" maxlength="2000">${form.notes()}</textarea>
        </label>

        <div class="journal-actions">
            <button type="submit">Save</button>
            <a href="${form.cancelHref()}">Cancel</a>
        </div>
    </form>

    <template id="found-row">
        <div class="journal-row-fields" data-row="found">
            @template.ecology.organism(name = "foundRef")
            @template.ecology.kindSelect(name = "foundKind", kinds = form.kinds())
            <input type="number" name="foundCount" min="1" value="1" placeholder="How many" aria-label="How many">
            <button type="button" class="secondary journal-small" data-remove-row>Remove</button>
        </div>
    </template>
    @template.ecology.pickerScript()
`)
