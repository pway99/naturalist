@import com.naturalist.ecology.console.LogViews
@import java.util.List

@param String name
@param String selected = ""
@param List<LogViews.KindChoice> kinds

<select name="${name}" aria-label="What happened">
    <option value="">What happened…</option>
    @for(LogViews.KindChoice kind : kinds)
        <option value="${kind.value()}" selected="${kind.value().equals(selected)}">${kind.label()}</option>
    @endfor
</select>
