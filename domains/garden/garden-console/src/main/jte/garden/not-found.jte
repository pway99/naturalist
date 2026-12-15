@param String name
@param String back = "/garden/planted-zones"

@template.layout.page(title = "Nothing planted here", content = @`
    <h1>Nothing planted here</h1>
    @if(name.isEmpty())
        <p>That planted zone is not in the garden.</p>
    @else
        <p>No planted zone named <code>${name}</code> is in the garden.</p>
    @endif
    <p><a href="${back}">Back to the planted zones</a></p>
`)
