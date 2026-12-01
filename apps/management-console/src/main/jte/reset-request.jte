@param boolean sent = false
@param String message = ""
@param String error = ""
@param String email = ""
@param String challengeSiteKey = ""
@param org.springframework.security.web.csrf.CsrfToken _csrf = null

<!DOCTYPE html>
<html lang="en" data-theme="light">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Reset your password — The Backyard Naturalist</title>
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

        @if(sent)
            <div class="success">${message}</div>
            <div class="auth-links">
                <a href="/login">Back to login</a>
            </div>
        @else
            @if(!error.isEmpty())
                <div class="error">${error}</div>
            @endif

            <p>Enter the email you sign in with and we'll send you a link to choose a new password.</p>
            <form method="post" action="/reset/request" class="auth-form">
                @if(_csrf != null)
                    <input type="hidden" name="${_csrf.getParameterName()}" value="${_csrf.getToken()}">
                @endif
                <div>
                    <label for="email">Email</label>
                    <input type="email" id="email" name="email" value="${email}" required autofocus>
                </div>
                @if(!challengeSiteKey.isEmpty())
                    <div class="cf-turnstile" data-sitekey="${challengeSiteKey}" data-action="reset"></div>
                @endif
                <button type="submit">Send reset link</button>
            </form>
            @if(!challengeSiteKey.isEmpty())
                <script src="https://challenges.cloudflare.com/turnstile/v0/api.js" async defer></script>
            @endif
            <div class="auth-links">
                <a href="/login">Back to login</a>
            </div>
        @endif
    </div>
</div>

</body>
</html>
