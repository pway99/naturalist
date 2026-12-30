@import com.naturalist.ecology.console.JournalViews
@import com.naturalist.ecology.journal.Found
@import java.util.List

@param JournalViews.SpottedRow row
@param List<JournalViews.Choice> wheres
<%-- One "What you saw" row of the zone stakeout form. Every field posts on every row, so the rows stay aligned. --%>
<div class="journal-row-fields" data-row="spotted">
    <label>In your words
        <input type="text" name="spottedWords" maxlength="${Found.Spotted.MAX_WORDS_LENGTH}" value="${row.words()}">
    </label>
    @template.ecology.organism(name = "spottedRef", value = row.ref(), label = row.name(), placeholder = "Its name, if known", typedName = "spottedTyped")
    <label>Where you looked
        <select name="spottedWhere">
            <option value="">Not said</option>
            @for(JournalViews.Choice choice : wheres)
                <option value="${choice.value()}" selected="${choice.value().equals(row.where())}">${choice.label()}</option>
            @endfor
        </select>
    </label>
    <input type="number" name="spottedCount" min="1" value="${row.count()}" placeholder="How many" aria-label="How many">
    <button type="button" class="secondary journal-small" data-remove-row>Remove</button>
</div>
