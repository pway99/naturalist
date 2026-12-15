@import com.naturalist.zone.console.ZoneViews

@param ZoneViews.NewForm form
@param String csrfParam = ""
@param String csrfToken = ""

@template.layout.page(title = "Add a zone", content = @`
    <h1>Add a zone</h1>
    @if(!form.errors().isEmpty())
        <div class="error" role="alert">
            <ul>
                @for(String message : form.errors())
                    <li>${message}</li>
                @endfor
            </ul>
        </div>
    @endif
    <form method="post" action="/zones/new" enctype="multipart/form-data">
        @template.zone.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
        <input type="hidden" name="then" value="${form.then()}">
        <label>Name
            <input type="text" name="name" maxlength="64" value="${form.name()}" required>
        </label>
        <label>Type
            <select name="type" required>
                @for(ZoneViews.Choice choice : form.types())
                    <option value="${choice.value()}" selected="${choice.selected()}">${choice.label()}</option>
                @endfor
            </select>
        </label>
        <label>Photos (optional, up to 10)
            <input type="file" name="photos" accept="image/*" multiple>
        </label>
        <label>Photos taken on
            <input type="date" name="takenOn" value="${form.takenOn()}" max="${form.today()}">
        </label>
        <button type="submit">Add zone</button>
        <a href="/zones">Cancel</a>
    </form>
`)
