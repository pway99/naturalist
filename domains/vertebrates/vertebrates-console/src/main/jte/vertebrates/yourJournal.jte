<%-- The private section of a rank page: the signed-in naturalist's own sightings with exactly this rank as a participant,
     newest first, each with the photos of it tagged with this rank. Null for a visitor who is not signed in, so no
     section is drawn. Every link goes into the owner-only journal. --%>
@import com.naturalist.vertebrates.VertebrateJournalSection
@import com.naturalist.ecology.journal.Sighting
@import com.naturalist.ecology.journal.SightingPhoto

@param VertebrateJournalSection journal = null

<%-- the request-attribute CSRF the app's interceptor writes: these consoles have no Spring Security of their own --%>
!{org.springframework.web.context.request.RequestAttributes _attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();}
!{String csrfParam = _attrs != null ? (String) _attrs.getAttribute("naturalistCsrfParam", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST) : null;}
!{String csrfToken = _attrs != null ? (String) _attrs.getAttribute("naturalistCsrfToken", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST) : null;}

@if(journal != null)
    <section class="your-journal" aria-labelledby="your-journal-heading">
        <h2 id="your-journal-heading">Your journal (only you see this)</h2>
        @if(journal.sightings().isEmpty())
            <p class="your-journal-empty">No sightings of this in your journal yet.</p>
        @else
            <ul class="journal-list">
                @for(Sighting sighting : journal.sightings().content())
                    <li>
                        <span class="journal-row"><a href="${journal.href(sighting)}">${journal.day(sighting)}</a></span>
                        @if(!journal.photosOf(sighting).isEmpty())
                            <ul class="journal-subject-photos">
                                @for(SightingPhoto photo : journal.photosOf(sighting))
                                    <li>
                                        <a href="${journal.photoHref(photo)}"><img src="${journal.tileHref(photo)}" alt="Your photo from ${journal.day(sighting)}" loading="lazy"></a>
                                        @if(!journal.shareStatus(photo).isEmpty())
                                            <p class="journal-share-status" role="status">${journal.shareStatus(photo)}</p>
                                        @endif
                                        @if(journal.canShare(photo))
                                            <form method="post" action="${journal.shareAction(photo)}" class="journal-share">
                                                @if(csrfParam != null && csrfToken != null)
                                                    <input type="hidden" name="${csrfParam}" value="${csrfToken}">
                                                @endif
                                                <input type="hidden" name="subject" value="${journal.shareSubject()}">
                                                <input type="hidden" name="back" value="${journal.pageUrl()}">
                                                <button type="submit" class="secondary journal-small">Share on this page</button>
                                            </form>
                                        @endif
                                    </li>
                                @endfor
                            </ul>
                        @endif
                    </li>
                @endfor
            </ul>
            @template.components.pager(page = journal.sightings(), baseUrl = journal.pageUrl(), pageParam = "journalPage")
        @endif
    </section>
@endif
