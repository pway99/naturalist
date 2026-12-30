@param String name

@template.layout.page(title = "Not in the catalog", content = @`
    <h1>Not in the catalog</h1>
    <p>No bird or reptile record named <code>${name}</code> is in the catalog.</p>
    <p><a href="/birds">Birds</a> &middot; <a href="/reptiles">Reptiles</a></p>
`)
