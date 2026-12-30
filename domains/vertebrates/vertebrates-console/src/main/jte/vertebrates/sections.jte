@import com.naturalist.vertebrates.GroupListing

@param GroupListing listing

@for(var section : listing.sections())
    <section class="group-section">
        <h2><a href="${section.url()}">${section.title()}</a></h2>
        @if(!section.cards().isEmpty())
            @template.vertebrates.cards(ranks = section.cards())
        @endif
    </section>
@endfor
@if(listing.sections().isEmpty())
    <p><em>None are in the catalogue yet.</em></p>
@endif
