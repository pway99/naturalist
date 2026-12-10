@param String name = ""
@param String rank = ""

<form method="get" action="/eol/lookup" class="eol-lookup">
    <label>Scientific name
        <input type="text" name="name" value="${name}" required>
    </label>
    <label>Rank (optional)
        <input type="text" name="rank" value="${rank}" placeholder="species">
    </label>
    <button type="submit">Look up</button>
</form>
