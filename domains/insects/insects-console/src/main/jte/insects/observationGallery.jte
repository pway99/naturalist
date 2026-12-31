@import com.naturalist.observation.OrganismObservation
@import com.naturalist.observation.OrganismImage
@import com.naturalist.insects.InsectObservationId
@import com.naturalist.insects.InsectRankName
@import com.naturalist.insects.InsectImageId
@import com.naturalist.photos.PhotoId
@import java.util.List
@import java.util.Map
@import java.util.Set

@param List<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> images = List.of()
@param Map<InsectImageId, OrganismObservation<InsectObservationId, InsectRankName>> observations = Map.of()
@param String alt = ""
@param String notesAction = ""
@param String returnPath = ""
@param String csrfParam = null
@param String csrfToken = null
@param boolean notesError = false
@param boolean observationError = false
@param boolean notesNotSavedError = false
@param Set<PhotoId> movable = Set.of()
@param String photoNotice = ""

@if(!photoNotice.isEmpty())
    <p class="photo-notice" role="status">${photoNotice}</p>
@endif
@if(!images.isEmpty())
    <section>
        <h2>Photo Gallery</h2>
        @if(notesError)
            <p class="error">Notes can be at most ${OrganismObservation.MAX_NOTES_LENGTH} characters; nothing was saved.</p>
        @endif
        @if(observationError)
            <p class="error">That observation could not be found; nothing was saved.</p>
        @endif
        @if(notesNotSavedError)
            <p class="error">Your notes were not saved.</p>
        @endif
        <div class="image-gallery">
            @for(var img : images)
                <figure class="observation-card">
                    <div class="photo-item">
                        <%-- The tile links to the photo; photo-view.js opens it over the page. --%>
                        <a href="/photos/${img.photo().value().toString()}" data-photo-view>
                            <img src="/photos/${img.photo().value().toString()}/tile"
                                 alt="${alt}"
                                 loading="lazy"
                                 onerror="this.onerror=null;this.src='/images/photo-not-found.svg'">
                        </a>
                        @template.components.wrongOrganism(
                            movable = movable.contains(img.photo()),
                            photo = img.photo().value().toString(),
                            domain = "insects",
                            rank = img.parentName().rank().name(),
                            name = img.parentName().value())
                    </div>
                    @if(observations.containsKey(img.id()))
                        !{var obs = observations.get(img.id());}
                        <figcaption>
                            @if(obs.location() != null)
                                <p class="obs-location">${obs.location()}</p>
                            @endif
                            @if(obs.area() != null)
                                <p class="obs-area">Observed in the area ${obs.area().describe()}</p>
                            @endif
                            @if(obs.identification() != null)
                                !{var id = obs.identification();}
                                <div class="obs-identification">
                                    @if(id.confidence() != null)
                                        <p class="obs-confidence">
                                            <span class="obs-confidence-value">${String.format("%.0f%%", id.confidence() * 100)}</span> confidence
                                        </p>
                                    @endif
                                    <details class="id-evidence">
                                        <summary>Why this ID?</summary>
                                        <p>${id.evidence()}</p>
                                    </details>
                                    @if(!id.alternatives().isEmpty())
                                        <p class="id-alternatives-label">Also considered</p>
                                        <ul class="id-alternatives">
                                            @for(var alt2 : id.alternatives())
                                                <li>
                                                    <em>${alt2.scientificName().value()}</em>@if(alt2.commonName() != null) (${alt2.commonName()})@endif
                                                    @if(alt2.confidence() != null)
                                                        <span class="id-alternative-confidence">${String.format("%.0f%%", alt2.confidence() * 100)}</span>
                                                    @endif
                                                </li>
                                            @endfor
                                        </ul>
                                    @endif
                                </div>
                            @endif
                            @if(!notesAction.isEmpty())
                                <form method="post" action="${notesAction}" class="obs-notes-form">
                                    @if(csrfParam != null)
                                        <input type="hidden" name="${csrfParam}"
                                               value="${csrfToken}">
                                    @endif
                                    <input type="hidden" name="observationId" value="${obs.id().value().toString()}">
                                    <input type="hidden" name="returnPath" value="${returnPath}">
                                    <label class="obs-notes-label">Your notes</label>
                                    <textarea name="notes" rows="2"
                                              placeholder="Your field notes...">${obs.notes() != null ? obs.notes() : ""}</textarea>
                                    <button type="submit">Save notes</button>
                                </form>
                            @endif
                        </figcaption>
                    @endif
                </figure>
            @endfor
        </div>
    </section>
@endif
