@import com.naturalist.ecology.console.JournalViews
@import java.util.List

@param String name
@param String selected = ""
@param List<JournalViews.KindChoice> kinds

<select name="${name}" aria-label="What happened">
    <option value="">What happened…</option>
    @for(JournalViews.KindChoice kind : kinds)
        <option value="${kind.value()}" selected="${kind.value().equals(selected)}">${kind.label()}</option>
    @endfor
</select>
