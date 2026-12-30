@import com.naturalist.vertebrates.VertebrateCladeTrail

@param VertebrateCladeTrail cladeTrail = VertebrateCladeTrail.none()
@param String redescribeNotice = ""

@template.layout.page(title = "Birds and reptiles", content = @`
    @template.vertebrates.nav(cladeTrail = cladeTrail)
    <h1>Birds and reptiles</h1>
    @if(!redescribeNotice.isEmpty())
        <p class="redescribe-notice" role="status">${redescribeNotice}</p>
    @endif
    <p>Animals with a backbone. <a href="/vertebrates/clades/vertebrata">What is a vertebrate?</a></p>
    <div class="entity-grid">
        <article>
            <header><a href="/birds"><strong>Birds</strong></a></header>
            <p class="description-preview">Feathers, a beak and two wings.</p>
        </article>
        <article>
            <header><a href="/reptiles"><strong>Reptiles</strong></a></header>
            <p class="description-preview">Snakes, lizards and turtles.</p>
        </article>
    </div>
    <section>
        <h2>Where they meet</h2>
        <p>
            On the tree of life both sit on one branch, <a href="/vertebrates/clades/reptilia">Reptilia</a>. Birds came from
            <a href="/vertebrates/clades/dinosauria">dinosaurs</a>, so a robin is a closer relative of a crocodile than a
            lizard is.
        </p>
    </section>
    <p><a href="/vertebrates/orders">Orders</a> &middot; <a href="/vertebrates/families">Families</a>
        &middot; <a href="/vertebrates/genera">Genera</a></p>
`)
