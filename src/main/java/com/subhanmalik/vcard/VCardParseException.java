package com.subhanmalik.vcard;

/** Thrown by {@link VCardParser} in strict mode, with the offending line number. */
public final class VCardParseException extends RuntimeException {

    private final int lineNumber;

    public VCardParseException(String message, int lineNumber) {
        super(message + " (line " + lineNumber + ")");
        this.lineNumber = lineNumber;
    }

    public VCardParseException(String message) {
        super(message);
        this.lineNumber = -1;
    }

    public int lineNumber() {
        return lineNumber;
    }
}
