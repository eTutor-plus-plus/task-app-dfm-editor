package at.jku.dke.dfm.editor.api;

import at.jku.dke.dfm.core.parser.DfmParseException;
import at.jku.dke.dfm.editor.security.RequestSizeLimitFilter;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(DfmParseException.class)
    public ResponseEntity<ParseErrors> handleParseException(
        DfmParseException exception,
        HttpServletRequest request) {
        var locale = ApiLanguage.resolve(request.getHeader(HttpHeaders.ACCEPT_LANGUAGE));
        return ResponseEntity.badRequest().body(new ParseErrors(exception.getErrors().stream()
            .map(error -> new ParseError(
                error.message(locale),
                error.line() > 0 ? error.line() : null,
                error.column() > 0 ? error.column() : null,
                error.code(),
                error.endLine() > 0 ? error.endLine() : null,
                error.endColumn() > 0 ? error.endColumn() : null,
                error.sourceFragment(),
                error.suggestedCorrection()))
            .toList()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ParseErrors> handleUnreadable(
        HttpMessageNotReadableException exception,
        HttpServletRequest request) {
        boolean german = ApiLanguage.isGerman(ApiLanguage.resolve(request.getHeader(HttpHeaders.ACCEPT_LANGUAGE)));
        boolean tooLarge = exception.getCause() instanceof RequestSizeLimitFilter.RequestTooLargeException;
        var message = tooLarge
            ? (german ? "Die Anfrage ist zu groß." : "Request body too large.")
            : (german ? "Die Anfrage konnte nicht gelesen werden." : "Request body could not be read.");
        return ResponseEntity.status(tooLarge ? HttpStatus.PAYLOAD_TOO_LARGE : HttpStatus.BAD_REQUEST)
            .body(ParseErrors.of(message));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ParseErrors> handleUnexpected(
        Exception exception,
        HttpServletRequest request) throws Exception {
        if (exception instanceof ErrorResponse) {
            throw exception;
        }
        LOGGER.error("Unexpected error while handling request", exception);
        var german = ApiLanguage.isGerman(ApiLanguage.resolve(request.getHeader(HttpHeaders.ACCEPT_LANGUAGE)));
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(ParseErrors.of(german ? "Interner Serverfehler." : "Internal server error."));
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ParseError(String message, Integer line, Integer column, String code,
                             Integer endLine, Integer endColumn, String sourceFragment, String suggestedCorrection) {
    }

    public record ParseErrors(List<ParseError> errors) {
        static ParseErrors of(String message) {
            return new ParseErrors(List.of(new ParseError(message, null, null, null, null, null, null, null)));
        }
    }
}
