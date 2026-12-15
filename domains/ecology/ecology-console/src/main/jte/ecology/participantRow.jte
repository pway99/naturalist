@import com.naturalist.ecology.journal.IdentifyRow

@param String ref = ""
@param String label = ""
@param String count = ""
@param String stage = ""
@param String mode = "search"
@param boolean canIdentify = false
@param String target = ""
<%-- One "Who took part" row. With canIdentify the row chooses how it names its organism: Search (the catalogue
     picker) or Identify from a photo (a photo and what in it to identify). The identify fields post only while the
     row is identifying, so the one identifyPhoto and identifyTarget a save takes come from the identifying row. --%>
!{boolean identifying = canIdentify && "identify".equals(mode);}

<div class="journal-row-fields" data-row="participant">
    @if(canIdentify)
        <input type="hidden" name="participantMode" value="${identifying ? "identify" : "search"}" class="journal-mode">
        <div class="journal-mode-toggle">
            <button type="button" class="secondary journal-small" data-mode="search" aria-pressed="${identifying ? "false" : "true"}">Search</button>
            <button type="button" class="secondary journal-small" data-mode="identify" aria-pressed="${identifying ? "true" : "false"}">Identify from a photo</button>
        </div>
    @endif
    <div class="journal-search" hidden="${identifying}">
        @template.ecology.organism(name = "participantRef", value = identifying ? "" : ref, label = identifying ? "" : label)
    </div>
    @if(canIdentify)
        <div class="journal-identify" hidden="${!identifying}">
            <input type="file" name="identifyPhoto" accept="image/*" disabled="${!identifying}" aria-label="Photo to identify">
            <input type="text" name="identifyTarget" maxlength="${IdentifyRow.MAX_TARGET_LENGTH}" value="${target}" disabled="${!identifying}"
                   placeholder="What should we identify?" aria-label="What should we identify?">
        </div>
    @endif
    <input type="number" name="participantCount" min="1" value="${count}" placeholder="How many" aria-label="How many">
    <input type="text" name="participantStage" maxlength="40" value="${stage}" placeholder="Life stage" aria-label="Life stage">
    <button type="button" class="secondary journal-small" data-remove-row>Remove</button>
</div>
