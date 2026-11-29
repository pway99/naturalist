package com.naturalist.observability;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares that this method or constructor throws, or catches, without observing first, on purpose, because no
 * observation can be placed there. The {@code NoUnobservedThrow} recipe does not mark its sites. Use it as a last
 * resort, for one site at a time, with the reason written out: almost every unobserved throw is a J1 finding to fix
 * ({@code docs/observability-standards.md}).
 */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.METHOD, ElementType.CONSTRUCTOR})
public @interface SuppressUnobservedThrow {

    /** Why no observation can come before this throw or in this catch. */
    String value();
}
