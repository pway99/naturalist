@import com.naturalist.vertebrates.GroupListing
@import com.naturalist.vertebrates.VertebrateCladeTrail

@param GroupListing listing
@param VertebrateCladeTrail cladeTrail = VertebrateCladeTrail.none()

@template.layout.page(title = "Birds", content = @`
    @template.vertebrates.nav(cladeTrail = cladeTrail)
    <h1>Birds</h1>
    <p>
        Feathers, a beak and two wings. No other living animal has feathers.
        <a href="/vertebrates/clades/aves">Is a bird a reptile?</a>
    </p>
    <p><a href="/vertebrates/orders">Orders</a> &middot; <a href="/vertebrates/families">Families</a>
        &middot; <a href="/vertebrates/genera">Genera</a></p>
    @template.vertebrates.sections(listing = listing)
`)
