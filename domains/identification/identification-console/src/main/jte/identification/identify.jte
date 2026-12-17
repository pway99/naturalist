@import com.naturalist.ecology.journal.IdentifyRow
@import com.naturalist.ecology.journal.Sighting

@param String limit = null
@param String error = null

<%-- The CSRF token comes from plain request attributes the app's header interceptor sets, not a Spring Security
     CsrfToken-typed @param, so this template stays compilable against this module's classpath. --%>
!{var _attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();}
!{var _csrfParam = _attrs != null ? (String) _attrs.getAttribute("naturalistCsrfParam", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST) : null;}
!{var _csrfToken = _attrs != null ? (String) _attrs.getAttribute("naturalistCsrfToken", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST) : null;}

@template.layout.page(
    title = "Identify something",
    content = @`
        <div class="identify-page">
            <h1>Identify something</h1>
            @if(limit != null)
                @if("PER_USER".equals(limit))
                    <p role="alert">You've reached your daily identification limit.
                       It resets tomorrow -- try again then.</p>
                @elseif("RATE".equals(limit))
                    <p role="alert">Too many identification requests right now.
                       Please wait a moment and try again.</p>
                @elseif("WAITING".equals(limit))
                    <p role="alert">You have 3 identifications in progress — check back when one finishes.</p>
                @elseif("BUSY".equals(limit))
                    <p role="alert">Two identifications are already running. Please wait a few seconds and try again.</p>
                @else
                    <p role="alert">Identification is temporarily unavailable due to high demand.
                       Please try again later.</p>
                @endif
            @endif
            @if("image".equals(error))
                <p class="error">That file is not a JPEG, PNG or WebP photo under 20 MB.</p>
            @elseif("area".equals(error))
                <p class="error">The area could not be read; nothing was identified.</p>
            @elseif("notes".equals(error))
                <p class="error">Notes can be at most ${Sighting.MAX_NOTES_LENGTH} characters; nothing was identified.</p>
            @elseif("target".equals(error))
                <p class="error">Say what to identify, in at most ${IdentifyRow.MAX_TARGET_LENGTH} characters; nothing was identified.</p>
            @endif
            <p>Upload a photo, say what in it to identify, and Claude will suggest an identification.
               You can verify the result against authoritative references.</p>

            <form id="identify-form" action="/identify" method="post"
                  enctype="multipart/form-data">
                @if(_csrfParam != null)
                    <input type="hidden" name="${_csrfParam}" value="${_csrfToken}">
                @endif

                <div class="form-group">
                    <label for="image">Photo</label>
                    <input type="file" id="image" name="image"
                           accept="image/*" capture="environment" required>
                </div>

                <img id="image-preview" style="display:none; max-width:400px; margin:1rem 0;"
                     alt="Preview">

                <div class="form-group">
                    <label for="target">What should we identify?</label>
                    <input type="text" id="target" name="target" required
                           maxlength="${IdentifyRow.MAX_TARGET_LENGTH}"
                           placeholder="e.g. the orange butterfly">
                </div>

                <input type="hidden" name="areaLat" value="">
                <input type="hidden" name="areaLon" value="">
                <p id="area-line" class="area-line" aria-live="polite" hidden>Area: <span id="area-text"></span> <button type="button" id="area-clear">Clear</button></p>

                <div class="form-group">
                    <label for="location">Where (optional)</label>
                    <input type="text" id="location" name="location"
                           placeholder="e.g. backyard, Redding CA">
                </div>

                <div class="form-group">
                    <label for="capturedAt">Date observed</label>
                    <input type="text" id="capturedAt" name="capturedAt"
                           placeholder="YYYY-MM-DDTHH:MM:SSZ">
                </div>

                <div class="form-group">
                    <label for="notes">Notes (optional)</label>
                    <textarea id="notes" name="notes" rows="3"
                              placeholder="Habitat, behavior, weather..."></textarea>
                </div>

                <button type="submit">Identify</button>
            </form>

            <section class="identify-examples">
                <div class="identify-examples-group">
                    <h2>Photos that work</h2>
                    <div style="display:flex; flex-wrap:wrap; gap:0.75rem;">
                        <figure style="margin:0;">
                            <img src="/identification/examples/works-skipper.jpg" width="160" height="120"
                                 alt="A skipper on clover">
                            <figcaption>Skipper on clover</figcaption>
                        </figure>
                        <figure style="margin:0;">
                            <img src="/identification/examples/works-carpenter-bee.jpg" width="160" height="120"
                                 alt="A carpenter bee at a Polygala">
                            <figcaption>Carpenter bee at a <em>Polygala</em></figcaption>
                        </figure>
                        <figure style="margin:0;">
                            <img src="/identification/examples/works-painted-lady.jpg" width="160" height="120"
                                 alt="A painted lady on a scented geranium">
                            <figcaption>Painted lady on a scented geranium</figcaption>
                        </figure>
                    </div>
                </div>
                <div class="identify-examples-group">
                    <h2>Better kept as a picture of a place</h2>
                    <figure style="margin:0;">
                        <img src="/identification/examples/place-garden-bed.jpg" width="160" height="120"
                             alt="A wide view of a garden bed">
                        <figcaption>A wide garden bed</figcaption>
                    </figure>
                    <p>One thing up close identifies best.</p>
                </div>
            </section>
        </div>

        <script src="/js/image-upload.js"></script>
    `
)
