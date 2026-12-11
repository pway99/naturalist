@param String name

@template.layout.page(title = "Photo not added", content = @`
    <h1>Photo not added</h1>
    <p class="error">That file is not a JPEG, PNG or WebP photo under 20 MB that this site can read, so it was not added.</p>
    <p><a href="/insects/${name}">Back to the insect, to try another photo</a></p>
`)
