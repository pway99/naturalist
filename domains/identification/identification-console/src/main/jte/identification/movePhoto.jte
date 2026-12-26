@import com.naturalist.identification.IdentificationCommand
@import com.naturalist.identification.console.RankPhotoViews
@import com.naturalist.observation.OrganismObservation

@param RankPhotoViews.MoveForm form

<%-- The CSRF token comes from plain request attributes the app's header interceptor sets, as on identify.jte. --%>
!{var _attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();}
!{var _csrfParam = _attrs != null ? (String) _attrs.getAttribute("naturalistCsrfParam", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST) : null;}
!{var _csrfToken = _attrs != null ? (String) _attrs.getAttribute("naturalistCsrfToken", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST) : null;}
!{RankPhotoViews.SightingFields sighting = form.sighting();}

@template.layout.page(title = "Move this photo", content = @`
    <h1>Move this photo</h1>
    <div class="move-photo-now">
        <a class="move-photo-tile" href="/photos/${form.photo()}" data-photo-view>
            <img src="/photos/${form.photo()}/tile" alt="The photo to move"
                 onerror="this.onerror=null;this.src='/images/photo-not-found.svg'">
        </a>
        <p class="move-photo-from">Now on: <a class="move-photo-link" href="${form.backHref()}"><em>${form.organism()}</em></a></p>
    </div>
    @if(!form.refusal().isEmpty())
        <div class="error" role="alert">${form.refusal()}</div>
    @endif
    <form method="post" action="${form.action()}" class="move-photo">
        @if(_csrfParam != null)
            <input type="hidden" name="${_csrfParam}" value="${_csrfToken}">
        @endif
        <fieldset class="move-photo-part">
            <legend>What is it?</legend>
            <div class="move-photo-field" data-organism-search>
                <label for="organism-search">Search for the organism it is</label>
                <input type="hidden" name="to" value="${form.to()}">
                <input type="search" id="organism-search" name="search" value="${form.toLabel()}" autocomplete="off">
                <ul class="move-photo-choices" aria-label="Organisms found" hidden></ul>
            </div>
            <div class="move-photo-field">
                <label for="links">Or give its EOL page</label>
                <textarea id="links" name="links" rows="3" aria-describedby="links-help">${form.links()}</textarea>
                <small id="links-help" class="move-photo-hint">For example https://eol.org/pages/39963034 — then any other sources, one per line.</small>
            </div>
        </fieldset>
        @if(sighting != null)
            <fieldset class="move-photo-part">
                <legend>About this photo</legend>
                <div class="move-photo-field">
                    <label for="seenOn">Seen on</label>
                    <input type="date" id="seenOn" name="seenOn" value="${sighting.seenOn()}" required>
                </div>
                <div class="move-photo-field">
                    <label for="where">Where</label>
                    <input type="text" id="where" name="where" value="${sighting.where()}"
                           maxlength="${IdentificationCommand.MAX_LOCATION_LENGTH}" aria-describedby="where-was not-kept">
                    <small id="where-was" class="move-photo-hint">@if(!sighting.oldWhere().isEmpty())was: ${sighting.oldWhere()}@endif</small>
                </div>
                <div class="move-photo-field">
                    <label for="notes">Notes</label>
                    <textarea id="notes" name="notes" rows="3" maxlength="${OrganismObservation.MAX_NOTES_LENGTH}"
                              aria-describedby="notes-was not-kept">${sighting.notes()}</textarea>
                    <small id="notes-was" class="move-photo-hint">@if(!sighting.oldNotes().isEmpty())was: ${sighting.oldNotes()}@endif</small>
                </div>
                <p id="not-kept" class="move-photo-hint">The old place and notes are not kept.</p>
            </fieldset>
        @endif
        <div class="move-photo-actions">
            <button type="submit" class="move-photo-submit">Move photo</button>
            <a class="move-photo-link" href="${form.backHref()}">Cancel</a>
        </div>
    </form>
    <script src="/js/organism-search.js" defer></script>
`)
