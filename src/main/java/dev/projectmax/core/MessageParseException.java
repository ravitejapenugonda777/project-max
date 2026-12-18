package dev.projectmax.core;

/** Thrown when the input is not well-formed XML. */
public class MessageParseException extends Exception {
    private static final long serialVersionUID = 1L;

    public MessageParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
