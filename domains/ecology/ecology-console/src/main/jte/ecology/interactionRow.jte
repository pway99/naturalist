@import com.naturalist.ecology.console.LogViews
@import java.util.List

@param LogViews.InteractionRow row
@param List<LogViews.ParticipantRow> participants
@param List<LogViews.KindChoice> kinds

<div class="log-row-fields" data-row="interaction">
    <select name="interactionSubject" aria-label="Who">
        <option value="">Who…</option>
        @for(LogViews.ParticipantRow each : participants)
            <option value="${each.ref()}" selected="${each.ref().equals(row.subject())}">${each.label()}</option>
        @endfor
    </select>
    @template.ecology.kindSelect(name = "interactionKind", selected = row.kind(), kinds = kinds)
    <select name="interactionObject" aria-label="To whom">
        <option value="">To whom…</option>
        @for(LogViews.ParticipantRow each : participants)
            <option value="${each.ref()}" selected="${each.ref().equals(row.object())}">${each.label()}</option>
        @endfor
    </select>
    <button type="button" class="secondary log-small" data-remove-row>Remove</button>
</div>
