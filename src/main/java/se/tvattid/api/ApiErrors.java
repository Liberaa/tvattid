package se.tvattid.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import se.tvattid.booking.BookingException;

/**
 * Errors from the API as RFC 9457 problem details. Broken requests (bad JSON,
 * missing fields) are handled by the base class the same way.
 */
@RestControllerAdvice(basePackages = "se.tvattid.api")
class ApiErrors extends ResponseEntityExceptionHandler {

    @ExceptionHandler(BookingException.class)
    ProblemDetail bookingRejected(BookingException rejected) {
        HttpStatus status = switch (rejected.getReason()) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case SLOT_TAKEN -> HttpStatus.CONFLICT;
            case NOT_YOURS -> HttpStatus.FORBIDDEN;
            case ALREADY_STARTED, TOO_FAR_AHEAD, ONE_PER_DAY, LIMIT_REACHED, NO_HOUSEHOLD ->
                    HttpStatus.UNPROCESSABLE_CONTENT;
        };
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, rejected.getMessage());
        problem.setTitle(status.getReasonPhrase());
        problem.setProperty("reason", rejected.getReason().name());
        return problem;
    }
}
