package in.bhairavi.app.notification.application;

/** Sends one push message to one phone (Firebase in production, a fake in tests). */
public interface PushGateway {

    /** The phone's token is no longer valid (app removed, data cleared): forget it. */
    class DeadTokenException extends Exception {
        public DeadTokenException(String message) {
            super(message);
        }
    }

    void send(String token, String title, String body, String link, String tag) throws DeadTokenException, Exception;
}
