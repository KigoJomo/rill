package ke.kigo.rill;

/** Reads one supported institution's messages. Pure Java; never throws. */
interface SmsParser {
    /** {@code received} is when the phone got the message, for messages that don't state a time. */
    Reading read(String body, long received);
}
