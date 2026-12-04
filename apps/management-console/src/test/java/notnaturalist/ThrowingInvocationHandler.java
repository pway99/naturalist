package notnaturalist;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;

/**
 * Stands in for MyBatis's {@code MapperProxy}: the handler behind a JDK proxy of a mapper interface,
 * outside {@code com.naturalist}, so the first {@code com.naturalist} frame of what it throws is the
 * generated {@code $ProxyN} class, not anything in the code base. Lives outside the code base's
 * package on purpose.
 */
public final class ThrowingInvocationHandler implements InvocationHandler {

    private final String detail;

    public ThrowingInvocationHandler(String detail) {
        this.detail = detail;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) {
        throw new IllegalStateException(detail);
    }
}
