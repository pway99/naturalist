@param String kind = "compound"
@param String name
@param String back = "/chemistry"

@template.layout.page(title = "Not in the catalog", content = @`
    <h1>Not in the catalog</h1>
    <p>No ${kind} named <code>${name}</code> is in the catalog.</p>
    <p><a href="${back}">Back to the list</a></p>
`)
