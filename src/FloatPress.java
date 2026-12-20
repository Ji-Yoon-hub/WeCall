package local.wecall;

/** One outcome per touch sequence, including when a long press changes the foreground app. */
final class FloatPress {
    enum Result { NONE, TAP, HOLD, DRAG }
    private boolean pending, dragging;
    private long deadline;

    void down(long time, int timeout) {
        pending=true;
        dragging=false;
        deadline=time+timeout;
    }
    void cancel() { pending=dragging=false; }
    boolean dragging() { return dragging; }
    boolean move(boolean beyondSlop) {
        if(pending && beyondSlop) {
            pending=false;
            dragging=true;
        }
        return dragging;
    }
    Result timeout(long now) {
        if(!pending || now<deadline)return Result.NONE;
        pending=false;
        return Result.HOLD;
    }
    Result up(long time, boolean beyondSlop) {
        Result result=move(beyondSlop)?Result.DRAG:
                !pending?Result.NONE:time>=deadline?Result.HOLD:Result.TAP;
        cancel();
        return result;
    }
}
