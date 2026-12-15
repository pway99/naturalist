@import com.naturalist.ecology.console.JournalViews

@param JournalViews.SightingForm form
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
    @if(form.answer() != null)
        <section class="journal-model-answer">
            @if(form.answer().commonName() != null || form.answer().scientificName() != null)
                <p><strong>The identifier's answer (model-written):</strong>
                    @if(form.answer().commonName() != null)${form.answer().commonName()}@endif
                    @if(form.answer().scientificName() != null) (<em>${form.answer().scientificName()}</em>)@endif</p>
            @endif
            @if(form.answer().modelNote() != null)
                <p><strong>The identifier's reply (model-written):</strong> ${form.answer().modelNote()}</p>
            @endif
        </section>
    @endif
    <form method="post" action="${form.action()}" class="journal-form" enctype="multipart/form-data">
        @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
        <label>When
            <input type="datetime-local" name="observedOn" value="${form.observedOn()}" required>
        </label>

        <fieldset>
            <legend>Who took part</legend>
            <div id="participants">
                @for(JournalViews.ParticipantRow row : form.participants())
                    @template.ecology.participantRow(ref = row.ref(), label = row.label(), count = row.count(), stage = row.stage(),
                        mode = row.mode(), canIdentify = form.canIdentify(), target = form.identifyTarget())
                @endfor
                @if(form.participants().isEmpty())
                    @template.ecology.participantRow(canIdentify = form.canIdentify())
                @endif
            </div>
            <button type="button" class="secondary" data-add="participant-row" data-into="participants">Add another organism</button>
        </fieldset>

        <fieldset>
            <legend>What happened between them (optional)</legend>
            <div id="interactions">
                @for(JournalViews.InteractionRow row : form.interactions())
                    @template.ecology.interactionRow(row = row, participants = form.participants(), kinds = form.kinds())
                @endfor
            </div>
            <button type="button" class="secondary" data-add="interaction-row" data-into="interactions">Add an interaction</button>
        </fieldset>

        @template.ecology.placeFields(places = form.places(), then = "sighting")
        <label>Notes (optional)
            <textarea name="notes" rows="4" maxlength="2000">${form.notes()}</textarea>
        </label>

        @if(form.photos())
            <label>Photos (optional, up to 10)
                <input type="file" name="photos" accept="image/*" multiple>
            </label>
        @endif

        <div class="journal-actions">
            <button type="submit">Save</button>
            <a href="${form.cancelHref()}">Cancel</a>
        </div>
    </form>

    <template id="participant-row">
        @template.ecology.participantRow(canIdentify = form.canIdentify())
    </template>
    <template id="interaction-row">
        @template.ecology.interactionRow(row = new JournalViews.InteractionRow("", "", ""), participants = java.util.List.of(), kinds = form.kinds())
    </template>
    @template.ecology.pickerScript()
`)
