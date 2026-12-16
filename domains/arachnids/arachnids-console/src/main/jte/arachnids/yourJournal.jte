<%-- The private section of a rank page: the signed-in naturalist's own sightings with exactly this rank as a participant,
     newest first, each with the photos of it tagged with this rank. Null for a visitor who is not signed in, so no
     section is drawn. Every link goes into the owner-only journal. --%>
@import com.naturalist.arachnids.ArachnidJournalSection
@import com.naturalist.ecology.journal.Sighting
@import com.naturalist.ecology.journal.SightingPhoto

@param ArachnidJournalSection journal = null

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
                                    <li><a href="${journal.photoHref(photo)}"><img src="${journal.tileHref(photo)}" alt="Your photo from ${journal.day(sighting)}" loading="lazy"></a></li>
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
