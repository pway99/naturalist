package com.naturalist.console.auth;

import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Authenticated naturalist principal. Carries the {@link NaturalistName} so the
 * {@link CurrentNaturalist} seam can resolve identity without re-parsing a username.
 * Building the principal is the single point where an account becomes a NaturalistName;
 * every downstream reader sees the typed name (see design: seam discipline).
 * <p>
 * Login username is the account {@code email}. {@code VISION} is carried as a plain
 * granted authority (not a role) alongside {@code ROLE_NATURALIST}, present only when
 * the backing account's access level is {@code VISION}. {@code VERIFIED} is carried the same way,
 * present only once the account's email is verified: it gates the member writes (sightings,
 * photos, notes), so a never-verified registration owns no content and can be purged whole
 * (launch item 1.5).
 * <p>
 * The constructor refuses a principal Spring Security could not use: a missing or invalid
 * {@code naturalistName}, or a blank {@code email} (the username) or {@code passwordHash}. The
 * authorities are built here and always hold {@code ROLE_NATURALIST}.
 */
public final class NaturalistPrincipal implements UserDetails {

    /** The authority a verified email carries; {@code SecurityConfiguration} requires it for member writes. */
    public static final String VERIFIED = "VERIFIED";

    private static final Observer observer = Observer.forClass(NaturalistPrincipal.class);

    private final NaturalistName naturalistName;
    private final String givenName;
    private final String email;
    private final String passwordHash;
    private final boolean accountNonLocked;
    private final Collection<GrantedAuthority> authorities;

    public NaturalistPrincipal(NaturalistName naturalistName, String givenName, String email,
                               String passwordHash, boolean hasVision, boolean emailVerified,
                               boolean accountNonLocked) {
        observer.arguments("constructor", i -> i
                .entityName(naturalistName, "naturalistName")
                .notBlank(givenName, "givenName")
                .notBlank(email, "email")
                .notBlank(passwordHash, "passwordHash"))
                .throwWhenInvalid();
        this.naturalistName = naturalistName;
        this.givenName = givenName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.accountNonLocked = accountNonLocked;
        ArrayList<GrantedAuthority> auths = new ArrayList<GrantedAuthority>();
        auths.add(new SimpleGrantedAuthority("ROLE_NATURALIST"));
        if (hasVision) auths.add(new SimpleGrantedAuthority("VISION"));
        if (emailVerified) auths.add(new SimpleGrantedAuthority(VERIFIED));
        this.authorities = List.copyOf(auths);
    }

    public NaturalistName naturalistName() {
        return naturalistName;
    }

    public String givenName() {
        return givenName;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return accountNonLocked;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
