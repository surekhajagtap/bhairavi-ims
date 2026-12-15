package in.bhairavi.app.task.domain;

/**
 * To do → In progress → Done (remark / photo) or Can't do (reason); the person who gave it then Accepts (Closed) or
 * Reopens (back to To do). A to-do someone gives themselves, or an automatic one, closes when it is done.
 */
public enum TaskStatus {
    TODO, IN_PROGRESS, DONE, CANT_DO, CLOSED;

    public boolean open() {
        return this == TODO || this == IN_PROGRESS;
    }
}
