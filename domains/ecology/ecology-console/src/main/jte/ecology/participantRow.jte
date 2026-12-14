@param String ref = ""
@param String label = ""
@param String count = ""
@param String stage = ""

<div class="journal-row-fields" data-row="participant">
    @template.ecology.organism(name = "participantRef", value = ref, label = label)
    <input type="number" name="participantCount" min="1" value="${count}" placeholder="How many" aria-label="How many">
    <input type="text" name="participantStage" maxlength="40" value="${stage}" placeholder="Life stage" aria-label="Life stage">
    <button type="button" class="secondary journal-small" data-remove-row>Remove</button>
</div>
