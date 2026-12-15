@param String reason
@param String target
@param String commonName = null
@param String scientificName = null
@param String evidence = null
@param String placementLine = null
@param String addressSeen = null
@param String modelNote = null

@template.layout.page(
    title = "Not kept",
    content = @`
        <div class="identify-page">
            <h1>Not kept</h1>
            @if("REVEALS_ADDRESS".equals(reason))
                <p class="error">Your photo shows ${addressSeen}. We don't keep photos that could show where someone lives. Crop it out or take a closer photo, then try again.</p>
            @elseif("NO_RECEIVER".equals(reason))
                <p class="error">The Backyard Naturalist can't keep ${commonName} yet.</p>
            @elseif("NOT_FOUND".equals(reason))
                <p class="error">We couldn't find ${target} in this photo.</p>
                @if(modelNote != null)
                    <p class="model-note"><strong>The identifier's reply (model-written):</strong> ${modelNote}</p>
                @endif
            @elseif("TOO_MANY".equals(reason))
                <p class="error">Too much in this photo to pick one organism: get closer to the one you mean.</p>
                @if(modelNote != null)
                    <p class="model-note"><strong>The identifier's reply (model-written):</strong> ${modelNote}</p>
                @endif
            @elseif("UNPLACEABLE".equals(reason))
                <p class="error">The answer for ${target} could not be placed in a part of the tree of life this site keeps, so nothing was kept.</p>
            @endif

            @if(commonName != null)
                <section class="not-kept-answer">
                    <h2>The identifier's answer</h2>
                    <p>${commonName}@if(scientificName != null) (<em>${scientificName}</em>)@endif</p>
                    @if(evidence != null)
                        <p>${evidence}</p>
                    @endif
                    @if(placementLine != null)
                        <p>EOL places it in: ${placementLine}</p>
                    @else
                        <p>EOL could not place it.</p>
                    @endif
                </section>
            @endif

            <p>Nothing was stored, and the photo was deleted. This identification counts toward your allowance.</p>
            @if("NOT_FOUND".equals(reason))
                <p><a href="/identify">Go back and try different words</a></p>
            @else
                <p><a href="/identify">Identify another photo</a></p>
            @endif
        </div>
    `
)
