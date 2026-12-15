@import com.naturalist.ecology.console.JournalViews
@import java.util.List

@param JournalViews.InteractionRow row
@param List<JournalViews.ParticipantRow> participants
@param List<JournalViews.KindChoice> kinds

<div class="journal-row-fields" data-row="interaction">
    <select name="interactionSubject" aria-label="Who">
        <option value="">Who…</option>
        @for(JournalViews.ParticipantRow each : participants)
            @if(!each.ref().isBlank())
                <option value="${each.ref()}" selected="${each.ref().equals(row.subject())}">${each.label()}</option>
            @endif
        @endfor
    </select>
    @template.ecology.kindSelect(name = "interactionKind", selected = row.kind(), kinds = kinds)
    <select name="interactionObject" aria-label="To whom">
        <option value="">To whom…</option>
        @for(JournalViews.ParticipantRow each : participants)
            @if(!each.ref().isBlank())
                <option value="${each.ref()}" selected="${each.ref().equals(row.object())}">${each.label()}</option>
            @endif
        @endfor
    </select>
    <button type="button" class="secondary journal-small" data-remove-row>Remove</button>
</div>
