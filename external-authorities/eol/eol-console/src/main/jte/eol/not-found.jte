@param String what
@param String back = "/eol"

@template.layout.page(title = what, content = @`
    <h1>${what}</h1>
    <p>EOL holds nothing at this address.</p>
    <p><a href="${back}">Back</a></p>
`)
