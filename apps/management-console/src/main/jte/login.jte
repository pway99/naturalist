@param boolean loginFailed = false
@param boolean loggedOut = false
@param boolean passwordChanged = false
@param String challengeSiteKey = ""
@param String challengeMessage = ""
@param org.springframework.security.web.csrf.CsrfToken _csrf

<!DOCTYPE html>
<html lang="en" data-theme="light">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Login — The Backyard Naturalist</title>
    <link rel="stylesheet" href="/css/pico.min.css">
    <link rel="stylesheet" href="/css/naturalist.css">
    <style>
        .login-container {
            display: flex;
            align-items: center;
            justify-content: center;
            min-height: 100vh;
            padding: 1rem;
        }

        .login-card {
            background: var(--parchment);
            border: 1px solid var(--sepia-rule);
            box-shadow: var(--plate-shadow);
            padding: 2rem;
            border-radius: 0.5rem;
            max-width: 400px;
            width: 100%;
        }

        .login-card h1 {
            margin-top: 0;
            text-align: center;
        }

        .login-form {
            display: flex;
            flex-direction: column;
            gap: 1rem;
        }

        .login-form input {
            padding: 0.75rem;
            border: 1px solid var(--pico-card-border-color);
            border-radius: 0.25rem;
        }

        .login-form button {
            padding: 0.75rem;
            background: var(--pico-primary);
            color: white;
            border: none;
            border-radius: 0.25rem;
            cursor: pointer;
            font-weight: 600;
        }

        .login-form button:hover {
            background: var(--pico-primary-hover);
        }

        .error {
            background: rgba(200, 100, 100, 0.8);
            color: #FAF8F5;
            padding: 0.75rem;
            border-radius: 0.25rem;
            margin-bottom: 1rem;
        }

        .forgot-password {
            margin: 0.75rem 0 0;
            text-align: center;
        }

        .logout {
            background: rgba(100, 150, 100, 0.8);
            color: #FAF8F5;
            padding: 0.75rem;
            border-radius: 0.25rem;
            margin-bottom: 1rem;
        }
    </style>
</head>
<body>
<div class="login-container">
    <div class="login-card">
        <h1>The Backyard Naturalist</h1>

        @if(loginFailed)
            <div class="error">Login failed. Please check your username and password.</div>
        @endif

        @if(!challengeMessage.isEmpty())
            <div class="error">${challengeMessage}</div>
        @endif

        @if(loggedOut)
            <div class="logout">You have been logged out.</div>
        @endif

        @if(passwordChanged)
            <div class="logout">Your password has been changed — please sign in.</div>
        @endif

        <form method="post" action="/login" class="login-form">
            @if(_csrf != null)
                <input type="hidden" name="${_csrf.getParameterName()}" value="${_csrf.getToken()}">
            @endif
            <div>
                <label for="username">Email</label>
                <input type="text" id="username" name="username" required autofocus>
            </div>
            <div>
                <label for="password">Password</label>
                <input type="password" id="password" name="password" required>
            </div>
            @if(!challengeSiteKey.isEmpty())
                <div class="cf-turnstile" data-sitekey="${challengeSiteKey}" data-action="login"></div>
            @endif
            <button type="submit">Login</button>
        </form>
        <p class="forgot-password"><a href="/reset/request">Forgot your password?</a></p>
        <p><a href="/register">New here? Join</a></p>
        @if(!challengeSiteKey.isEmpty())
            <script src="https://challenges.cloudflare.com/turnstile/v0/api.js" async defer></script>
        @endif
    </div>
</div>

</body>
</html>
