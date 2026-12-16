@import com.naturalist.data.Page
@import com.naturalist.ecology.console.JournalViews
@import java.util.List

@param List<JournalViews.ReviewRow> rows
@param Page<?> page
@param String notice = ""
@param String csrfParam = ""
@param String csrfToken = ""

@template.layout.page(title = "Photo reviews", content = @`
    @template.admin.nav(current = "photo-reviews")
    <section class="photo-reviews">
        <h1>Photo reviews</h1>
        <p>Journal photos naturalists asked to share on an organism's public page, oldest first. Approving shares the
            photo on that page as the naturalist's observation; returning it sends your note back to them. Where and
            what they wrote stay private.</p>

        @if(!notice.isEmpty())
            <p class="photo-reviews-notice" role="status">${notice}</p>
        @endif

        @if(rows.isEmpty())
            <p><em>No photos are waiting for review.</em></p>
        @else
            <ul class="photo-reviews-list">
                @for(JournalViews.ReviewRow row : rows)
                    <li class="photo-review">
                        <a href="/admin/photo-reviews/${row.id()}/image" target="_blank" rel="noopener">
                            <img class="photo-review-image" src="/admin/photo-reviews/${row.id()}/image"
                                 alt="Photo submitted for ${row.subject()}" loading="lazy">
                        </a>
                        <div class="photo-review-detail">
                            <h2>${row.subject()}</h2>
                            <p>Submitted by ${row.naturalist()} on ${row.submittedOn()}</p>
                            @if(row.identified())
                                <p class="photo-review-identification">
                                    <strong>Identified by the model (${row.confidence()}):</strong> ${row.evidence()}
                                </p>
                            @endif
                            <ul class="photo-review-searches">
                                @for(JournalViews.Link search : row.searches())
                                    <li><a href="${search.href()}" target="_blank" rel="noopener noreferrer">${search.label()}</a></li>
                                @endfor
                            </ul>
                            <form method="post" action="/admin/photo-reviews/${row.id()}/approve"
                                  class="photo-review-action">
                                @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
                                <button type="submit">Approve</button>
                            </form>
                            <form method="post" action="/admin/photo-reviews/${row.id()}/return"
                                  class="photo-review-action">
                                @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
                                <label>Note for the naturalist
                                    <textarea name="note" rows="2" maxlength="2000" required></textarea>
                                </label>
                                <button type="submit" class="secondary">Return with note</button>
                            </form>
                        </div>
                    </li>
                @endfor
            </ul>
        @endif

        @template.components.pager(page = page, baseUrl = "/admin/photo-reviews")
    </section>
`)
