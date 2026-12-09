package at.jku.dke.dfm.editor.api;

import at.jku.dke.dfm.core.parser.DfmParseException;
import at.jku.dke.dfm.editor.security.RequestSizeLimitFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(DfmParseException.class)
    public ResponseEntity<ParseErrors> handleParseException(DfmParseException exception) {
        return ResponseEntity.badRequest().body(new ParseErrors(exception.getErrors().stream()
            .map(error -> new ParseError(
                error.message(),
                error.line() > 0 ? error.line() : null,
                error.column() > 0 ? error.column() : null))
            .toList()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ParseErrors> handleUnreadable(HttpMessageNotReadableException exception) {
        boolean tooLarge = exception.getCause() instanceof RequestSizeLimitFilter.RequestTooLargeException;
        return ResponseEntity.status(tooLarge ? HttpStatus.PAYLOAD_TOO_LARGE : HttpStatus.BAD_REQUEST)
            .body(ParseErrors.of(tooLarge ? "Request body too large." : "Request body could not be read."));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ParseErrors> handleUnexpected(Exception exception) throws Exception {
        if (exception instanceof ErrorResponse) {
            throw exception;
        }
        LOGGER.error("Unexpected error while handling request", exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(ParseErrors.of("Internal server error."));
    }

    public record ParseError(String message, Integer line, Integer column) {
    }

    public record ParseErrors(List<ParseError> errors) {
        static ParseErrors of(String message) {
            return new ParseErrors(List.of(new ParseError(message, null, null)));
        }
    }
}
