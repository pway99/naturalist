package com.naturalist.restapi;

import com.naturalist.infrastructure.RestApi;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Turns what an API controller throws into the problem shape ({@link Problems}). It applies to {@link RestApi}
 * controllers only, so a console page that throws still gets the console's error page.
 */
@RestControllerAdvice(annotations = RestApi.class)
class ApiProblems {

    private static final Observer observer = Observer.forClass(ApiProblems.class);

    /** A parameter the caller left out or sent in a form it cannot be read in: the caller's mistake. */
    @ExceptionHandler({MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ProblemDetail unreadable(Exception refused) {
        observer.refused("unreadable", "requestReadable").observe(Level.INFO);
        return Problems.of(HttpStatus.BAD_REQUEST, "The request's parameters could not be read.");
    }

    /** A method the route does not answer. */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    @ResponseStatus(HttpStatus.METHOD_NOT_ALLOWED)
    ProblemDetail methodNotAllowed(HttpRequestMethodNotSupportedException refused) {
        observer.refused("methodNotAllowed", "methodSupported").observe(Level.INFO);
        return Problems.of(HttpStatus.METHOD_NOT_ALLOWED, "This route does not answer that method.");
    }

    /** Anything else is ours: noticed, and answered without a word of what went wrong. */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    ProblemDetail failed(Exception failure) {
        MethodObserver methodObserver = observer.forMethod("failed");
        // the answer to a failure never fails itself: without the failure it is counted, and the caller gets the same 500
        if (!methodObserver.arguments(i -> i
                .notNull(failure, "failure"))
                .observe(Level.WARN)
                .isNotValid()) {
            methodObserver.noticeError("apiHandle", failure, Handling.SWALLOWED);
        }
        return Problems.of(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong on our side.");
    }
}
