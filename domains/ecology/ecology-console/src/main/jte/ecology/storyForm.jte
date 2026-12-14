@import com.naturalist.ecology.console.JournalViews

@param JournalViews.StoryForm form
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
        <label>Title
            <input type="text" name="title" maxlength="120" value="${form.title()}" required>
        </label>
        <label>Story
            <textarea name="body" rows="10" maxlength="10000" required>${form.body()}</textarea>
        </label>
        <fieldset>
            <legend>Sightings it draws on</legend>
            @if(form.sightings().isEmpty())
                <p>You have no sightings yet.</p>
            @endif
            @for(JournalViews.LinkChoice choice : form.sightings())
                <label class="journal-check"><input type="checkbox" name="sighting" value="${choice.id()}" checked="${choice.linked()}"> ${choice.label()}</label>
            @endfor
        </fieldset>
        <fieldset>
            <legend>Stakeouts it draws on</legend>
            @if(form.stakeouts().isEmpty())
                <p>You have no stakeouts yet.</p>
            @endif
            @for(JournalViews.LinkChoice choice : form.stakeouts())
                <label class="journal-check"><input type="checkbox" name="stakeout" value="${choice.id()}" checked="${choice.linked()}"> ${choice.label()}</label>
            @endfor
        </fieldset>
        <div class="journal-actions">
            <button type="submit">Save</button>
            <a href="${form.cancelHref()}">Cancel</a>
        </div>
    </form>
`)
