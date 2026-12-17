package se.tvattid.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import se.tvattid.booking.BookingException;

/** A page asked for something that does not exist (a removed room, a bad link). */
@ControllerAdvice(basePackages = "se.tvattid.web")
class PageErrors {

    @ExceptionHandler({BookingException.class, MethodArgumentTypeMismatchException.class})
    @ResponseStatus(HttpStatus.NOT_FOUND)
    String notFound() {
        return "error/404";
    }
}
