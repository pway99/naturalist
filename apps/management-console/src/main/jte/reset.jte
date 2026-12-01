@param boolean valid = true
@param String token = ""
@param String error = ""
@param String message = ""
@param org.springframework.security.web.csrf.CsrfToken _csrf = null

<!DOCTYPE html>
<html lang="en" data-theme="light">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Choose a new password — The Backyard Naturalist</title>
    <link rel="stylesheet" href="/css/pico.min.css">
    <link rel="stylesheet" href="/css/naturalist.css">
    <style>
        .auth-container {
            display: flex;
            align-items: center;
            justify-content: center;
            min-height: 100vh;
            padding: 1rem;
        }

        .auth-card {
            background: var(--parchment);
            border: 1px solid var(--sepia-rule);
            box-shadow: var(--plate-shadow);
            padding: 2rem;
            border-radius: 0.5rem;
            max-width: 440px;
            width: 100%;
        }

        .auth-card h1 {
            margin-top: 0;
            text-align: center;
        }

        .auth-form {
            display: flex;
            flex-direction: column;
            gap: 1rem;
        }

        .auth-form input {
            padding: 0.75rem;
            border: 1px solid var(--pico-card-border-color);
            border-radius: 0.25rem;
        }

        .auth-form button {
            padding: 0.75rem;
            background: var(--pico-primary);
            color: white;
            border: none;
            border-radius: 0.25rem;
            cursor: pointer;
            font-weight: 600;
        }

        .auth-form button:hover {
            background: var(--pico-primary-hover);
        }

        .auth-form small {
            color: var(--pico-muted-color);
        }

        .error {
            background: rgba(200, 100, 100, 0.8);
            color: #FAF8F5;
            padding: 0.75rem;
            border-radius: 0.25rem;
            margin-bottom: 1rem;
        }

        .success {
            background: rgba(100, 150, 100, 0.8);
            color: #FAF8F5;
            padding: 0.75rem;
            border-radius: 0.25rem;
            margin-bottom: 1rem;
        }

        .auth-links {
            margin-top: 1.25rem;
            text-align: center;
        }

        .auth-card p {
            margin-bottom: 1rem;
        }
    </style>
</head>
<body>
<div class="auth-container">
    <div class="auth-card">
        <h1>The Backyard Naturalist</h1>

        @if(valid)
            @if(!error.isEmpty())
                <div class="error">${error}</div>
            @endif

            <form method="post" action="/reset" class="auth-form">
                @if(_csrf != null)
                    <input type="hidden" name="${_csrf.getParameterName()}" value="${_csrf.getToken()}">
                @endif
                <input type="hidden" name="token" value="${token}">
                <div>
                    <label for="password">New password</label>
                    <input type="password" id="password" name="password" minlength="8" required autofocus>
                    <small>At least 8 characters.</small>
                </div>
                <div>
                    <label for="confirmation">Type it again</label>
                    <input type="password" id="confirmation" name="confirmation" minlength="8" required>
                </div>
                <button type="submit">Set new password</button>
            </form>
        @else
            <div class="error">${message}</div>
            <div class="auth-links">
                <a href="/reset/request">Request a new link</a>
            </div>
        @endif
    </div>
</div>

</body>
</html>
