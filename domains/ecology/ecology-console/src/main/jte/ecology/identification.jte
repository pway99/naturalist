@import com.naturalist.ecology.console.JournalViews
@import com.naturalist.ecology.journal.IdentifyRow

@param JournalViews.RequestPage page
@param String csrfParam = ""
@param String csrfToken = ""

@template.layout.page(title = "Identifying a photo", content = @`
    <h1>${page.status()}</h1>
    @for(String notice : page.notices())
        <p role="alert">${notice}</p>
    @endfor
    @if(!page.errors().isEmpty())
        <div class="error" role="alert">
            <ul class="journal-list">
                @for(String message : page.errors())
                    <li>${message}</li>
                @endfor
            </ul>
        </div>
    @endif
    @if(!page.sentence().isEmpty())
        <p class="error">${page.sentence()}</p>
    @endif
    @if(!page.tileHref().isEmpty())
        <img class="journal-request-photo" src="${page.tileHref()}" alt="The photo to identify">
    @endif
    @if(page.answer() != null)
        <section class="journal-model-answer">
            @if(page.answer().commonName() != null || page.answer().scientificName() != null)
                <p><strong>The identifier's answer (model-written):</strong>
                    @if(page.answer().commonName() != null)${page.answer().commonName()}@endif
                    @if(page.answer().scientificName() != null) (<em>${page.answer().scientificName()}</em>)@endif</p>
            @endif
            @if(page.answer().modelNote() != null)
                <p><strong>The identifier's reply (model-written):</strong> ${page.answer().modelNote()}</p>
            @endif
            @if(page.answer().evidence() != null)
                <p><strong>What it saw (model-written):</strong> ${page.answer().evidence()}</p>
            @endif
        </section>
    @endif
    @if(page.settled())
        <h2>Try again</h2>
        <form method="post" action="${page.retryAction()}" class="journal-form" enctype="multipart/form-data">
            @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
            <label>What to identify
                <input type="text" name="target" value="${page.target()}" maxlength="${IdentifyRow.MAX_TARGET_LENGTH}" required>
            </label>
            @if(page.needsPhoto())
                <label>A new photo
                    <input type="file" name="photo" accept="image/*" required>
                </label>
            @else
                <label>Another photo (optional: leave empty to use the same one)
                    <input type="file" name="photo" accept="image/*">
                </label>
            @endif
            <button type="submit">Try again</button>
        </form>
    @endif
    <form method="post" action="${page.discardAction()}" class="journal-inline"
          onsubmit="return confirm('Discard this request and its photo?');">
        @template.ecology.csrf(csrfParam = csrfParam, csrfToken = csrfToken)
        <button type="submit" class="secondary">Discard</button>
    </form>
    <p class="journal-actions"><a href="/journal">Back to the journal</a></p>
`)
