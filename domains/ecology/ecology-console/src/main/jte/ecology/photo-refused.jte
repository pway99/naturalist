@param String back
@param String csrfParam = ""
@param String csrfToken = ""

@template.layout.page(title = "Photo not added", content = @`
    <h1>Photo not added</h1>
    <p class="error">That file is not a JPEG, PNG or WebP photo under 20 MB that this site can read, so it was not added.</p>
    <p><a href="${back}">Back to the sighting, to try another photo</a></p>
`)
