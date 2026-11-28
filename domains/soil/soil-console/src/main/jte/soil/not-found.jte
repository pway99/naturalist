@param String kind
@param String name
@param String back = "/soil/profiles"

@template.layout.page(title = "Not in the soil records", content = @`
    <h1>Not in the soil records</h1>
    <p>No ${kind} named <code>${name}</code> is in the soil records.</p>
    <p><a href="${back}">Back to the list</a></p>
`)
