@import com.naturalist.vertebrates.GroupListing
@import com.naturalist.vertebrates.VertebrateCladeTrail

@param GroupListing listing
@param VertebrateCladeTrail cladeTrail = VertebrateCladeTrail.none()

@template.layout.page(title = "Reptiles", content = @`
    @template.vertebrates.nav(cladeTrail = cladeTrail)
    <h1>Reptiles</h1>
    <p>
        Snakes, lizards and turtles: scaly skin, and most of them bask in the sun to get warm.
        <a href="/vertebrates/clades/aves">Is a bird a reptile?</a>
    </p>
    <p class="watch-notice"><strong>Watch, don't touch.</strong> Some snakes are venomous, and you can't always tell which one
        you are looking at.</p>
    <p><a href="/vertebrates/orders">Orders</a> &middot; <a href="/vertebrates/families">Families</a>
        &middot; <a href="/vertebrates/genera">Genera</a></p>
    @template.vertebrates.sections(listing = listing)
`)
