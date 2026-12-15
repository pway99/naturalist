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
    <form method="post" action="/zones/new">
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
        <button type="submit">Add zone</button>
        <a href="/zones">Cancel</a>
    </form>
`)
