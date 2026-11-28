@param String kind
@param String name
@param String back

@template.layout.page(title = "Not in the library", content = @`
    <h1>Not in the library</h1>
    <p>No ${kind} named <code>${name}</code> is in the library.</p>
    <p><a href="${back}">Back to the list</a></p>
`)
